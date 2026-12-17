package net.gitsaibot.af;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.text.format.DateUtils;
import android.util.Log;
import android.widget.RemoteViews;

import androidx.preference.PreferenceManager;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import net.gitsaibot.af.data.AfDataUpdateException;
import net.gitsaibot.af.data.AfMetSunTimeData;
import net.gitsaibot.af.data.AfMetWeatherData;
import net.gitsaibot.af.data.AfOpenMeteoData;
import net.gitsaibot.af.data.AfTimeZoneData;
import net.gitsaibot.af.util.AfLocationInfo;
import net.gitsaibot.af.util.AfViewInfo;
import net.gitsaibot.af.util.AfWidgetInfo;
import net.gitsaibot.af.widget.AfDetailedWidget;
import net.gitsaibot.af.widget.AfWidgetDataException;
import net.gitsaibot.af.widget.AfWidgetDrawException;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

public class AfUpdate {

    private final static String TAG = "AfUpdate";

    public static final int WIDGET_STATE_MESSAGE = 1;
    public static final int WIDGET_STATE_RENDER = 2;

    private long mCurrentUtcTime;

    private Context mContext;

    private Uri mWidgetUri;

    private TimeZone mUtcTimeZone;

    private AfWidgetInfo mAfWidgetInfo;
    private AfSettings mAfSettings;

    // Last update error, shown on the widget so problems can be diagnosed without a computer
    private String mLastError = null;

    private AfUpdate(Context context, AfWidgetInfo afWidgetInfo, AfSettings afSettings) {
        mContext = context;
        mAfWidgetInfo = afWidgetInfo;
        mWidgetUri = afWidgetInfo.getWidgetUri();
        mAfSettings = afSettings;

        mUtcTimeZone = TimeZone.getTimeZone("UTC");
    }

    public static AfUpdate build(Context context, AfWidgetInfo afWidgetInfo, AfSettings afSettings)
    {
        return new AfUpdate(context, afWidgetInfo, afSettings);
    }

    public void process() throws Exception {
        if (mAfWidgetInfo == null)
        {
            Log.d(TAG, "process(): Failed to start update. Missing widget info.");
            return;
        }

        AfViewInfo afViewInfo = mAfWidgetInfo.getViewInfo();
        if (afViewInfo == null)
        {
            Log.d(TAG, "process(): Failed to start update. Missing view info.");
            return;
        }

        AfLocationInfo afLocationInfo = afViewInfo.getLocationInfo();
        if (afLocationInfo == null)
        {
            Log.d(TAG, "process(): Failed to start update. Missing location info.");
            return;
        }

        Log.d(TAG, "process(): Started processing. " + mAfWidgetInfo.toString());

        mCurrentUtcTime = Calendar.getInstance(mUtcTimeZone).getTimeInMillis();

        final int totalNumAttempts = 3;
        int numAttemptsRemaining = totalNumAttempts;
        boolean updateSuccess = false, drawSuccess = false;

        boolean shouldUpdate = isDataUpdateNeeded(afLocationInfo);
        boolean isWifiConnectionMissing = false;
        boolean isRateLimited = false;

        do {
            if (numAttemptsRemaining != totalNumAttempts) {
                updateWidgetRemoteViews("Delay before attempt #" + (totalNumAttempts - numAttemptsRemaining + 1), false);
                Thread.sleep(10000);
            }

            if (shouldUpdate) {
                if (!mAfSettings.getCachedWifiOnly() || isWiFiAvailable()) {
                    try {
                        updateData(afLocationInfo);
                        updateSuccess = true;
                        isWifiConnectionMissing = false;
                    }
                    catch (AfDataUpdateException e) {
                        mLastError = e.getMessage() != null ? e.getMessage() : e.toString();
                        if (e.reason == AfDataUpdateException.Reason.RATE_LIMITED) {
                            isRateLimited = true;
                            numAttemptsRemaining = 0;
                        }
                        Log.d(TAG, String.format("update() failed: %s", e));
                    }
                    catch (Exception e) {
                        mLastError = e.toString();
                        Log.d(TAG, String.format("update() failed: %s", e));
                    }
                } else {
                    isWifiConnectionMissing = true;
                }
            }

            try {
                AfDetailedWidget widget = AfDetailedWidget.build(mContext, mAfWidgetInfo, afLocationInfo);
                updateWidgetRemoteViews(widget);
                drawSuccess = true;
            }
            catch (AfWidgetDrawException e) {
                Log.d(TAG, "process(): Failed to draw widget. AfWidgetDrawException=" + e.getMessage());
                e.printStackTrace();
                break;
            }
            catch (AfWidgetDataException e)
            {
                Log.d(TAG, "process(): Failed to draw widget. AfWidgetDataException=" + e.getMessage());
                e.printStackTrace();

                if (updateSuccess)
                {
                    updateSuccess = false;
                    break;
                }
                else
                {
                    shouldUpdate = true;
                }
            }
            catch (Exception e) {
                Log.d(TAG, "process(): Failed to draw widget. Exception=" + e.getMessage());
                e.printStackTrace();

                shouldUpdate = true;
            }
        } while (!drawSuccess && !updateSuccess && (--numAttemptsRemaining > 0));

        long updateTime = Long.MAX_VALUE;

        if (shouldUpdate && !updateSuccess) {
            if (mAfSettings.getCachedWifiOnly()) {
                SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(mContext);
                SharedPreferences.Editor editor = settings.edit();
                editor.putBoolean("global_needwifi", true);
                editor.apply();

                Log.d(TAG, "WiFi needed, but not connected!");
            }

            clearUpdateTimestamps(afLocationInfo);
            updateTime = Math.min(updateTime,
                System.currentTimeMillis()
                + 10 * DateUtils.MINUTE_IN_MILLIS
                + Math.round((float)(20 * 60) * Math.random()) * DateUtils.SECOND_IN_MILLIS);
        }

        if (!drawSuccess) {
            if (shouldUpdate && !updateSuccess) {
                if (isRateLimited) {
                    updateWidgetRemoteViews("API is currently rate limited", true);
                } else if (isWifiConnectionMissing) {
                    updateWidgetRemoteViews("WiFi is required and missing", true);
                } else {
                    String message = mContext.getString(R.string.widget_no_weather_data);
                    if (mLastError != null) {
                        String detail = mLastError.length() > 160 ? mLastError.substring(0, 160) + "..." : mLastError;
                        message = message + "\n" + detail;
                    }
                    updateWidgetRemoteViews(message, true);
                }
            } else {
                if (mAfSettings.getCachedUseSpecificDimensions()) {
                    PendingIntent pendingIntent = AfUtils.buildDisableSpecificDimensionsIntent(mContext, mWidgetUri);
                    AfUtils.updateWidgetRemoteViews(mContext, mAfWidgetInfo.getAppWidgetId(), "Draw failed!\nTap widget to revert to minimal dimensions", true, pendingIntent);
                } else {
                    updateWidgetRemoteViews(mContext.getString(R.string.widget_failed_to_draw), true);
                }
            }
        }

        scheduleUpdate(updateTime);

        Log.d(TAG, "process() ended!");
    }

    private boolean isWiFiAvailable() {
        ConnectivityManager connManager = (ConnectivityManager) mContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        final Network n = connManager.getActiveNetwork();

        if (n != null) {
            final NetworkCapabilities nc = connManager.getNetworkCapabilities(n);
            return (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
        }
        return false;
    }

    private void scheduleUpdate(long updateTime) {
        Calendar calendar = Calendar.getInstance();
        AfUtils.truncateHour(calendar);
        calendar.add(Calendar.HOUR, 1);

        // Add random interval to spread traffic
        calendar.add(Calendar.SECOND, (int)Math.round(180.0f * Math.random()));

        updateTime = Math.min(updateTime, calendar.getTimeInMillis());

        Data.Builder dataBuilder = new Data.Builder();
        dataBuilder.putString(AfWorker.KEY_ACTION, AfWorker.ACTION_UPDATE_WIDGET);
        dataBuilder.putString(AfWorker.KEY_WIDGET_URI, mWidgetUri.toString());

        long delay = updateTime - System.currentTimeMillis();

        OneTimeWorkRequest workRequest = new OneTimeWorkRequest.Builder(AfWorker.class)
                .setInputData(dataBuilder.build())
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build();

        WorkManager.getInstance(mContext).enqueueUniqueWork(mWidgetUri.toString(), ExistingWorkPolicy.REPLACE, workRequest);

        Log.d(TAG, "Scheduling next update for: " + (new SimpleDateFormat().format(updateTime)));
    }

    private Uri renderWidget(AfDetailedWidget widget, boolean isLandscape) throws AfWidgetDrawException, IOException {
        return renderWidget(widget, isLandscape, true);
    }

    /** Une image par thème : l'écran d'accueil choisit seul la version jour ou nuit (layout-night). */
    private Uri renderWidget(AfDetailedWidget widget, boolean isLandscape, boolean nuit) throws AfWidgetDrawException, IOException {
        Point dimensions;

        Point exactDimensions = mAfSettings.getExactDimensions(mAfWidgetInfo.getAppWidgetId(), isLandscape);

        if (mAfSettings.getCachedUseSpecificDimensions()) {
            // Manual calibration (device profile) wins over the size reported by the launcher
            dimensions = mAfSettings.getPixelDimensionsOrStandard(isLandscape);
        }
        else if (exactDimensions != null) {
            dimensions = exactDimensions;
        } else {
            dimensions = mAfSettings.getStandardPixelDimensions(mAfWidgetInfo.getNumColumns(), mAfWidgetInfo.getNumRows(), isLandscape, true);
        }

        Bitmap bitmap = widget.render(dimensions.x, dimensions.y, isLandscape, nuit);
        return AfUtils.storeBitmap(mContext, bitmap, mAfWidgetInfo.getAppWidgetId(), mCurrentUtcTime, isLandscape, nuit);
    }

    private void updateWidgetRemoteViews(AfDetailedWidget afDetailedWidget) throws AfWidgetDrawException, IOException
    {
        int orientationMode = mAfSettings.getCachedOrientationMode();

        RemoteViews updateView;

        if (orientationMode == AfUtils.ORIENTATION_PORTRAIT_FIXED) {
            Uri portraitNightUri = renderWidget(afDetailedWidget, false, true);
            Uri portraitDayUri = renderWidget(afDetailedWidget, false, false);
            updateView = new RemoteViews(mContext.getPackageName(),
                    mAfSettings.getCachedUseSpecificDimensions()
                    ? R.layout.widget_custom_fixed
                    : R.layout.widget_large_tiny_portrait);
            updateView.setImageViewUri(R.id.widgetImage, portraitDayUri);
            updateView.setImageViewUri(R.id.widgetImageNight, portraitNightUri);
            Log.d(TAG, "Updating portrait mode");
        }
        else if (orientationMode == AfUtils.ORIENTATION_LANDSCAPE_FIXED)
        {
            Uri landscapeNightUri = renderWidget(afDetailedWidget, true, true);
            Uri landscapeDayUri = renderWidget(afDetailedWidget, true, false);
            updateView = new RemoteViews(mContext.getPackageName(),
                    mAfSettings.getCachedUseSpecificDimensions()
                    ? R.layout.widget_custom_fixed
                    : R.layout.widget_large_tiny_landscape);
            updateView.setImageViewUri(R.id.widgetImage, landscapeDayUri);
            updateView.setImageViewUri(R.id.widgetImageNight, landscapeNightUri);
            Log.d(TAG, "Updating landscape mode");
        }
        else
        {
            Uri portraitDayUri = renderWidget(afDetailedWidget, false, false);
            Uri portraitNightUri = renderWidget(afDetailedWidget, false, true);
            Uri landscapeDayUri = renderWidget(afDetailedWidget, true, false);
            Uri landscapeNightUri = renderWidget(afDetailedWidget, true, true);

            updateView = new RemoteViews(mContext.getPackageName(),
                    mAfSettings.getCachedUseSpecificDimensions()
                    ? R.layout.widget_custom
                    : R.layout.widget_large_tiny);

            updateView.setImageViewUri(R.id.widgetImagePortrait, portraitDayUri);
            updateView.setImageViewUri(R.id.widgetImageLandscape, landscapeDayUri);
            updateView.setImageViewUri(R.id.widgetImagePortraitNight, portraitNightUri);
            updateView.setImageViewUri(R.id.widgetImageLandscapeNight, landscapeNightUri);

            Log.d(TAG, "Updating both portrait and landscape mode");
        }

        mAfSettings.setWidgetState(WIDGET_STATE_RENDER);

        // Comme The Fridge Door : toucher le widget ne fait rien. Ses réglages s'ouvrent depuis l'app
        // (Mes widgets) ou par le crayon du lanceur ; un widget sans lieu ou en erreur les ouvre encore.
        AppWidgetManager.getInstance(mContext).updateAppWidget(mAfWidgetInfo.getAppWidgetId(), updateView);
    }

    private boolean isDataUpdateNeeded(AfLocationInfo locationInfo) {
        if (locationInfo.getLastForecastUpdate() == null ||
                locationInfo.getForecastValidTo() == null ||
                locationInfo.getNextForecastUpdate() == null)
        {
            return true;
        }

        boolean shouldUpdate = false;
        int updateHours = mAfSettings.getCachedNumUpdateHours();

        if (updateHours == 0) {
            if (       (mCurrentUtcTime >= locationInfo.getLastForecastUpdate() + DateUtils.MINUTE_IN_MILLIS)
                    && (mCurrentUtcTime >= locationInfo.getNextForecastUpdate() || locationInfo.getForecastValidTo() < mCurrentUtcTime))
            {
                shouldUpdate = true;
            }
        } else {
            if (mCurrentUtcTime >= locationInfo.getLastForecastUpdate() + updateHours * DateUtils.HOUR_IN_MILLIS) {
                shouldUpdate = true;
            }
        }
        return shouldUpdate;
    }

    private void clearUpdateTimestamps(AfLocationInfo locationInfo) {
        locationInfo.setLastForecastUpdate(null);
        locationInfo.setForecastValidTo(null);
        locationInfo.setNextForecastUpdate(null);
        locationInfo.commit(mContext);
    }

    public void updateWidgetRemoteViews(String message, boolean overwrite)
    {
        PendingIntent configurationIntent = AfUtils.buildConfigurationIntent(mContext, mAfWidgetInfo.getWidgetUri());
        AfUtils.updateWidgetRemoteViews(mContext, mAfWidgetInfo.getAppWidgetId(), message, overwrite, configurationIntent);
    }

    private void updateData(AfLocationInfo afLocationInfo) throws AfDataUpdateException {
        Log.d(TAG, "updateData() started uri=" + afLocationInfo.getLocationUri());

        AfUtils.clearOldProviderData(mContext.getContentResolver());
        try {
            AfTimeZoneData.build(mContext, this).update(afLocationInfo, mCurrentUtcTime);
        } catch (Exception e) {
            // Not fatal: fall back to the phone's time zone
            Log.d(TAG, "Time zone lookup failed, using the device time zone: " + e);
            String tz = afLocationInfo.getTimeZone();
            if (tz == null || tz.trim().isEmpty() || tz.equalsIgnoreCase("null")) {
                afLocationInfo.setTimeZone(TimeZone.getDefault().getID());
                afLocationInfo.commit(mContext);
            }
        }

        try {
            AfMetSunTimeData.build(mContext, this).update(afLocationInfo, mCurrentUtcTime);
        } catch (Exception e) {
            // Not fatal: the graph is drawn without the day/night shading; retried next update
            Log.d(TAG, "Sun data failed: " + e);
        }

        int provider = mAfSettings.getCachedProvider();

        try {
            if (provider == AfUtils.PROVIDER_NMET) {
                AfMetWeatherData.build(mContext, this).update(afLocationInfo, mCurrentUtcTime);
            } else {
                // Auto and Open-Meteo: Météo-France models through Open-Meteo (includes wind gusts)
                AfOpenMeteoData.build(mContext, this).update(afLocationInfo, mCurrentUtcTime);
            }
        } catch (AfDataUpdateException e) {
            String detail = e.getMessage() != null ? e.getMessage() : e.toString();
            throw new AfDataUpdateException("Weather: " + detail, e.reason);
        } catch (RuntimeException e) {
            throw new AfDataUpdateException("Weather: " + e);
        }
    }

}
