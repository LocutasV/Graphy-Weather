package net.gitsaibot.af.location;

public class AfAddress {
    public String title;
    public String title_detailed;
    public String latitude;
    public String longitude;

    /** KMI / IRM city code when the address comes from the KMI city search, else null. */
    public Long kmiCityId;
    /** "BE", "NL" or "LU" for KMI cities (from the "(BE)" suffix of the KMI name). */
    public String countryCode;
}
