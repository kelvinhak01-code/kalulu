package zm.kalulu.domain;

import jakarta.persistence.Embeddable;

/**
 * A point on the map. Many places in Zambia have no street address, so we always keep
 * the GPS pin (lat/lng) plus a free-text description like "Opposite Manda Hill, blue gate".
 */
@Embeddable
public class Place {
    private String label;
    private String address;
    private Double lat;
    private Double lng;

    public Place() {}

    public Place(String label, String address, Double lat, Double lng) {
        this.label = label;
        this.address = address;
        this.lat = lat;
        this.lng = lng;
    }

    // ----- getters and setters -----

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }

    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
}
