package com.example.kakeibo.spot;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * スポットテーブル（spots）。基本設計書 5-1 (2) b に対応します。
 * name は {@code {"ja":"...","en":"..."}} 形式の多言語 JSON です。
 */
@Entity
@Table(name = "spots", uniqueConstraints = @UniqueConstraint(
        name = "uk_spots_source_external_id",
        columnNames = {"source", "external_id"}))
public class Spot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 400)
    private String name;

    @Column(nullable = false, length = 20)
    private String category;

    @Column(name = "spot_type", nullable = false, length = 20)
    private String spotType;

    @Column(name = "environment_type", nullable = false, length = 10)
    private String environmentType;

    @Column(nullable = false, length = 50)
    private String area;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "business_hours", length = 100)
    private String businessHours;

    @Column(name = "access_info", length = 200)
    private String accessInfo;

    @Column(length = 1000)
    private String description;

    @Column(name = "official_site_url", length = 2048)
    private String officialSiteUrl;

    @Column(length = 30)
    private String source;

    @Column(name = "external_id", length = 100)
    private String externalId;

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    @Column(name = "popularity_rate")
    private Integer popularityRate;

    @Column(name = "official_info_source_url", length = 2048)
    private String officialInfoSourceUrl;

    @Column(name = "official_info_quote", length = 4000)
    private String officialInfoQuote;

    @Column(name = "official_info_fetched_at")
    private LocalDateTime officialInfoFetchedAt;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "image_source_url", length = 2048)
    private String imageSourceUrl;

    @Column(name = "image_license", length = 500)
    private String imageLicense;

    @Column(name = "review_excerpt", length = 1000)
    private String reviewExcerpt;

    @Column(name = "crowd_score")
    private Integer crowdScore;

    @Column(name = "review_score", precision = 3, scale = 1)
    private BigDecimal reviewScore;

    @Column(name = "delete_flag")
    private Integer deleteFlag;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    protected Spot() {
    }

    public Spot(String name, String category, String area,
            BigDecimal latitude, BigDecimal longitude,
            String businessHours, String accessInfo,
            Integer crowdScore, BigDecimal reviewScore) {
        this.name = name;
        this.category = category;
        this.spotType = "major";
        this.environmentType = "outdoor";
        this.area = area;
        this.latitude = latitude;
        this.longitude = longitude;
        this.businessHours = businessHours;
        this.accessInfo = accessInfo;
        this.crowdScore = crowdScore;
        this.reviewScore = reviewScore;
        this.deleteFlag = 0;
        this.createdAt = LocalDateTime.now();
    }

    public Spot(String name, String category, String area, String spotType,
            BigDecimal latitude, BigDecimal longitude, String businessHours, String accessInfo,
            Integer crowdScore, BigDecimal reviewScore) {
        this(name, category, area, latitude, longitude, businessHours, accessInfo, crowdScore, reviewScore);
        this.spotType = "local".equals(spotType) ? "local" : "major";
    }

    public Spot(String name, String category, String area, String spotType, String environmentType,
            BigDecimal latitude, BigDecimal longitude, String businessHours, String accessInfo,
            String description, String reviewExcerpt, Integer crowdScore, BigDecimal reviewScore) {
        this(name, category, area, spotType, latitude, longitude, businessHours, accessInfo, crowdScore, reviewScore);
        this.environmentType = "indoor".equals(environmentType) ? "indoor" : "outdoor";
        this.description = description;
        this.reviewExcerpt = reviewExcerpt;
    }

    public Integer getId() {
        return id;
    }

    public void setSpotType(String spotType) {
        this.spotType = "local".equals(spotType) ? "local" : "major";
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setArea(String area) {
        this.area = area;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public void setBusinessHours(String businessHours) {
        this.businessHours = businessHours;
    }

    public void setAccessInfo(String accessInfo) {
        this.accessInfo = accessInfo;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getOfficialSiteUrl() {
        return officialSiteUrl;
    }

    public void setOfficialSiteUrl(String officialSiteUrl) {
        this.officialSiteUrl = officialSiteUrl;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getExternalId() {
        return externalId;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public Integer getPopularityRate() {
        return popularityRate;
    }

    public void setPopularityRate(Integer popularityRate) {
        this.popularityRate = popularityRate;
    }

    public String getOfficialInfoSourceUrl() { return officialInfoSourceUrl; }
    public void setOfficialInfoSourceUrl(String officialInfoSourceUrl) { this.officialInfoSourceUrl = officialInfoSourceUrl; }
    public String getOfficialInfoQuote() { return officialInfoQuote; }
    public void setOfficialInfoQuote(String officialInfoQuote) { this.officialInfoQuote = officialInfoQuote; }
    public LocalDateTime getOfficialInfoFetchedAt() { return officialInfoFetchedAt; }
    public void setOfficialInfoFetchedAt(LocalDateTime officialInfoFetchedAt) { this.officialInfoFetchedAt = officialInfoFetchedAt; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getImageSourceUrl() { return imageSourceUrl; }
    public void setImageSourceUrl(String imageSourceUrl) { this.imageSourceUrl = imageSourceUrl; }
    public String getImageLicense() { return imageLicense; }
    public void setImageLicense(String imageLicense) { this.imageLicense = imageLicense; }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public String getSpotType() { return spotType; }

    public String getEnvironmentType() { return environmentType; }

    public String getArea() {
        return area;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public String getBusinessHours() {
        return businessHours;
    }

    public String getAccessInfo() {
        return accessInfo;
    }

    public String getDescription() { return description; }

    public String getReviewExcerpt() { return reviewExcerpt; }

    public Integer getCrowdScore() {
        return crowdScore;
    }

    public BigDecimal getReviewScore() {
        return reviewScore;
    }

    public Integer getDeleteFlag() {
        return deleteFlag;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
