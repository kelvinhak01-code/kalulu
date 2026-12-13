package zm.kalulu.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
public class DriverProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    private VehicleType vehicleType;

    private String plateNumber;
    private String licenceNumber;
    private String nrcNumber;

    /** Zambia Police clearance certificate number, checked by Kalulu staff. */
    private String policeClearanceNumber;

    /** Photos of the documents (keys of private StoredFiles). */
    private String licencePhotoKey;
    private String nrcPhotoKey;
    private String policeClearancePhotoKey;

    /** Driver agreed in writing to the background check (needed under the Data Protection Act). */
    private boolean consentToBackgroundCheck;
    private Instant consentAt;

    @Enumerated(EnumType.STRING)
    private CheckStatus checkStatus = CheckStatus.PENDING;

    @Column(length = 1000)
    private String checkNotes;

    /** Comma-separated Offence names found during the check. */
    private String flaggedOffences;

    private Instant checkedAt;

    private String city;

    /** Weekly payouts go to this mobile money number. */
    private String mobileMoneyNumber;
    private String mobileMoneyNetwork; // MTN, AIRTEL, ZAMTEL

    private boolean online;
    private Double lat;
    private Double lng;
    private Instant lastSeen;

    public boolean canWork() {
        return checkStatus == CheckStatus.CLEARED && user.isActive();
    }

    // ----- getters and setters -----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public VehicleType getVehicleType() { return vehicleType; }
    public void setVehicleType(VehicleType vehicleType) { this.vehicleType = vehicleType; }

    public String getPlateNumber() { return plateNumber; }
    public void setPlateNumber(String plateNumber) { this.plateNumber = plateNumber; }

    public String getLicenceNumber() { return licenceNumber; }
    public void setLicenceNumber(String licenceNumber) { this.licenceNumber = licenceNumber; }

    public String getNrcNumber() { return nrcNumber; }
    public void setNrcNumber(String nrcNumber) { this.nrcNumber = nrcNumber; }

    public String getPoliceClearanceNumber() { return policeClearanceNumber; }
    public String getLicencePhotoKey() { return licencePhotoKey; }
    public void setLicencePhotoKey(String k) { this.licencePhotoKey = k; }
    public String getNrcPhotoKey() { return nrcPhotoKey; }
    public void setNrcPhotoKey(String k) { this.nrcPhotoKey = k; }
    public String getPoliceClearancePhotoKey() { return policeClearancePhotoKey; }
    public void setPoliceClearancePhotoKey(String k) { this.policeClearancePhotoKey = k; }
    public void setPoliceClearanceNumber(String policeClearanceNumber) { this.policeClearanceNumber = policeClearanceNumber; }

    public boolean isConsentToBackgroundCheck() { return consentToBackgroundCheck; }
    public void setConsentToBackgroundCheck(boolean consentToBackgroundCheck) { this.consentToBackgroundCheck = consentToBackgroundCheck; }

    public Instant getConsentAt() { return consentAt; }
    public void setConsentAt(Instant consentAt) { this.consentAt = consentAt; }

    public CheckStatus getCheckStatus() { return checkStatus; }
    public void setCheckStatus(CheckStatus checkStatus) { this.checkStatus = checkStatus; }

    public String getCheckNotes() { return checkNotes; }
    public void setCheckNotes(String checkNotes) { this.checkNotes = checkNotes; }

    public String getFlaggedOffences() { return flaggedOffences; }
    public void setFlaggedOffences(String flaggedOffences) { this.flaggedOffences = flaggedOffences; }

    public Instant getCheckedAt() { return checkedAt; }
    public void setCheckedAt(Instant checkedAt) { this.checkedAt = checkedAt; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getMobileMoneyNumber() { return mobileMoneyNumber; }
    public void setMobileMoneyNumber(String mobileMoneyNumber) { this.mobileMoneyNumber = mobileMoneyNumber; }

    public String getMobileMoneyNetwork() { return mobileMoneyNetwork; }
    public void setMobileMoneyNetwork(String mobileMoneyNetwork) { this.mobileMoneyNetwork = mobileMoneyNetwork; }

    public boolean isOnline() { return online; }
    public void setOnline(boolean online) { this.online = online; }

    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }

    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }

    public Instant getLastSeen() { return lastSeen; }
    public void setLastSeen(Instant lastSeen) { this.lastSeen = lastSeen; }
}
