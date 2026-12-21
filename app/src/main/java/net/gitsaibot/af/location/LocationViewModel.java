package net.gitsaibot.af.location;

import android.app.Application;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import net.gitsaibot.af.AfProvider.AfLocations;
import net.gitsaibot.af.AfProvider.AfLocationsColumns;
import net.gitsaibot.af.AfUtils;
import net.gitsaibot.af.data.KmiApi;
import net.gitsaibot.af.data.KmiForecastParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LocationViewModel extends AndroidViewModel {

    private final MutableLiveData<Cursor> locationsCursor = new MutableLiveData<>();
    private final MutableLiveData<List<AfAddress>> searchResults = new MutableLiveData<>();
    private final MutableLiveData<Integer> searchStatus = new MutableLiveData<>();

    // Open-Meteo geocoding (free, no account): https://open-meteo.com/en/docs/geocoding-api
    private static final List<String> detailedNameComponents = List.of("name", "admin4", "admin3", "admin2", "admin1", "country");

    public final static int INVALID_INPUT = 0;
    public final static int NO_CONNECTION = 1;
    public final static int SEARCH_CANCELLED = 2;
    public final static int SEARCH_SUCCESS = 4;
    public final static int NO_RESULTS = 5;
    public final static int INVALID_REQUEST = 8;
    public final static int LOCATION_ADDED = 9;
    public final static int SEARCH_ERROR = 100;

    public LocationViewModel(@NonNull Application application) {
        super(application);
        loadLocations();
    }

    public LiveData<Cursor> getLocations() {
        return locationsCursor;
    }

    public LiveData<List<AfAddress>> getSearchResults() {
        return searchResults;
    }

    public LiveData<Integer> getSearchStatus() {
        return searchStatus;
    }

    public void loadLocations() {
        new Thread(() -> {
            Cursor cursor = getApplication().getContentResolver().query(
                    AfLocations.CONTENT_URI,
                    null, null, null, null
            );
            locationsCursor.postValue(cursor);
        }).start();
    }

    public void deleteLocation(long id) {
        new Thread(() -> {
            getApplication().getContentResolver().delete(
                    ContentUris.withAppendedId(AfLocations.CONTENT_URI, id),
                    null, null);
            loadLocations();
        }).start();
    }

    public void updateLocationTitle(long id, String displayTitle) {
        new Thread(() -> {
            ContentValues values = new ContentValues();
            values.put(AfLocations.TITLE, displayTitle);
            getApplication().getContentResolver().update(
                    ContentUris.withAppendedId(AfLocations.CONTENT_URI, id),
                    values, null, null);
            loadLocations();
        }).start();
    }

    public void searchLocations(String query) {
        searchStatus.postValue(-1); // Busy
        new Thread(() -> {
            if (query == null || query.trim().isEmpty()) {
                searchStatus.postValue(INVALID_INPUT);
                return;
            }

            try {
                final int MAX_RESULTS = 7;
                URI uri = new URI("https", "geocoding-api.open-meteo.com", "/v1/search",
                        "name=" + query.trim() +
                                "&count=" + MAX_RESULTS +
                                "&language=" + Locale.getDefault().getLanguage() +
                                "&format=json", null);

                HttpURLConnection httpClient = AfUtils.setupHttpClient(uri.toURL(), getApplication());
                InputStream content = AfUtils.getGzipInputStream(httpClient);
                JSONObject jObject = new JSONObject(AfUtils.convertStreamToString(content));

                if (jObject.optBoolean("error", false)) {
                    searchStatus.postValue(INVALID_REQUEST);
                    return;
                }

                JSONArray results = jObject.optJSONArray("results");
                int numResults = results != null ? Math.min(results.length(), MAX_RESULTS) : 0;

                if (numResults <= 0) {
                    searchStatus.postValue(NO_RESULTS);
                    return;
                }

                List<AfAddress> addresses = new ArrayList<>();
                for (int i = 0; i < numResults; i++) {
                    try {
                        JSONObject result = results.getJSONObject(i);
                        AfAddress address = new AfAddress();
                        address.title = result.getString("name");
                        address.title_detailed = buildTitleDetailed(result);
                        address.latitude = Double.toString(result.getDouble("latitude"));
                        address.longitude = Double.toString(result.getDouble("longitude"));
                        addresses.add(address);
                    } catch (Exception e) { /* ignore malformed results */ }
                }

                if (!addresses.isEmpty()) {
                    searchResults.postValue(addresses);
                    searchStatus.postValue(SEARCH_SUCCESS);
                } else {
                    searchStatus.postValue(NO_RESULTS);
                }
            } catch (UnknownHostException e) {
                searchStatus.postValue(NO_CONNECTION);
            } catch (Exception e) {
                e.printStackTrace();
                searchStatus.postValue(SEARCH_ERROR);
            }
        }).start();
    }

    /** Searches the KMI / IRM city list (Belgium, the Netherlands, Luxembourg). */
    public void searchKmiCities(String query) {
        searchStatus.postValue(-1); // Busy
        new Thread(() -> {
            if (query == null || query.trim().isEmpty()) {
                searchStatus.postValue(INVALID_INPUT);
                return;
            }
            try {
                List<KmiApi.City> cities = KmiApi.searchCities(getApplication(), query);
                if (cities.isEmpty()) {
                    searchStatus.postValue(NO_RESULTS);
                    return;
                }
                final int MAX_RESULTS = 15;
                List<AfAddress> addresses = new ArrayList<>();
                for (KmiApi.City city : cities) {
                    if (addresses.size() >= MAX_RESULTS) break;
                    AfAddress address = new AfAddress();
                    address.title = city.plainName();
                    address.title_detailed = city.name + " \u2013 KMI/IRM";
                    address.kmiCityId = city.id;
                    address.countryCode = city.countryCode();
                    addresses.add(address);
                }
                searchResults.postValue(addresses);
                searchStatus.postValue(SEARCH_SUCCESS);
            } catch (UnknownHostException e) {
                searchStatus.postValue(NO_CONNECTION);
            } catch (Exception e) {
                e.printStackTrace();
                searchStatus.postValue(SEARCH_ERROR);
            }
        }).start();
    }

    /**
     * Saves a city found with the KMI search. KMI gives no coordinates, but they are
     * needed for the sunrise/sunset times (day/night shading) and to identify the
     * location in backups: they are looked up with the Open-Meteo geocoding service,
     * restricted to the city's country. When that fails, the centre of the country is
     * used (the forecast itself always uses the KMI city code).
     */
    public void addKmiLocation(AfAddress address) {
        searchStatus.postValue(-1); // Busy
        new Thread(() -> {
            double[] coordinates = null;
            try {
                coordinates = geocode(address.title, address.countryCode);
            } catch (Exception e) {
                e.printStackTrace();
            }
            if (coordinates == null) {
                coordinates = countryCentre(address.countryCode);
            }

            ContentValues values = new ContentValues();
            values.put(AfLocationsColumns.TITLE, address.title);
            values.put(AfLocationsColumns.TITLE_DETAILED, address.title_detailed);
            values.put(AfLocationsColumns.LATITUDE, coordinates[0]);
            values.put(AfLocationsColumns.LONGITUDE, coordinates[1]);
            values.put(AfLocationsColumns.TIME_ZONE, KmiForecastParser.KMI_ZONE.getId());
            values.put(AfLocationsColumns.KMI_CITY_ID, address.kmiCityId);
            getApplication().getContentResolver().insert(AfLocations.CONTENT_URI, values);

            searchStatus.postValue(LOCATION_ADDED);
            loadLocations();
        }).start();
    }

    private double[] geocode(String name, String countryCode) throws Exception {
        URI uri = new URI("https", "geocoding-api.open-meteo.com", "/v1/search",
                "name=" + name.trim() + "&count=10&language=en&format=json", null);
        HttpURLConnection httpClient = AfUtils.setupHttpClient(uri.toURL(), getApplication());
        InputStream content = AfUtils.getGzipInputStream(httpClient);
        JSONObject jObject = new JSONObject(AfUtils.convertStreamToString(content));
        JSONArray results = jObject.optJSONArray("results");
        if (results == null) return null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject r = results.optJSONObject(i);
            if (r == null) continue;
            String cc = r.optString("country_code", "");
            boolean countryMatches = countryCode != null
                    ? countryCode.equalsIgnoreCase(cc)
                    : (cc.equalsIgnoreCase("BE") || cc.equalsIgnoreCase("NL") || cc.equalsIgnoreCase("LU"));
            if (countryMatches && r.has("latitude") && r.has("longitude")) {
                return new double[] { r.getDouble("latitude"), r.getDouble("longitude") };
            }
        }
        return null;
    }

    private static double[] countryCentre(String countryCode) {
        if ("NL".equalsIgnoreCase(countryCode)) return new double[] { 52.13, 5.29 };
        if ("LU".equalsIgnoreCase(countryCode)) return new double[] { 49.82, 6.13 };
        return new double[] { 50.64, 4.67 }; // Belgium
    }

    private static String buildTitleDetailed(final JSONObject result) {
        StringBuilder titleDetailedSb = new StringBuilder();

        for (String key : detailedNameComponents) {
            if (result.has(key)) {
                String component = result.optString(key).trim();

                boolean isDuplicate = titleDetailedSb.toString().endsWith(component);
                if (!component.isEmpty() && !isDuplicate) {
                    if (titleDetailedSb.length() > 0) {
                        titleDetailedSb.append(", ");
                    }
                    titleDetailedSb.append(component);
                }
            }
        }
        return titleDetailedSb.toString();
    }
}
