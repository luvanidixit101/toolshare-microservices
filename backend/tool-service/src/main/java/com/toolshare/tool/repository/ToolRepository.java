package com.toolshare.tool.repository;

import com.toolshare.tool.model.Tool;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface ToolRepository extends JpaRepository<Tool, UUID>, JpaSpecificationExecutor<Tool> {

    interface NearbyToolProjection {
        UUID getId();
        Double getDistanceKm();
    }

    List<Tool> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    @Query(
            value = """
                    SELECT sub.id AS id, sub.distance_km AS distanceKm
                    FROM (
                        SELECT t.id AS id,
                               t.price_per_day AS price_per_day,
                               t.rating AS rating,
                               t.created_at AS created_at,
                               (6371.0 * acos(LEAST(1.0, GREATEST(-1.0,
                                   cos(radians(:lat)) * cos(radians(t.latitude)) *
                                   cos(radians(t.longitude) - radians(:lon)) +
                                   sin(radians(:lat)) * sin(radians(t.latitude))
                               )))) AS distance_km
                        FROM tools t
                        WHERE t.status = 'ACTIVE'
                          AND t.latitude IS NOT NULL
                          AND t.longitude IS NOT NULL
                          AND t.latitude BETWEEN :minLat AND :maxLat
                          AND t.longitude BETWEEN :minLon AND :maxLon
                          AND (:availableOnly = false OR t.available = true)
                          AND (:category IS NULL OR LOWER(t.category) = LOWER(:category))
                          AND (:keyword IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                               OR LOWER(t.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
                               OR LOWER(t.location) LIKE LOWER(CONCAT('%', :keyword, '%')))
                          AND (:minPrice IS NULL OR t.price_per_day >= :minPrice)
                          AND (:maxPrice IS NULL OR t.price_per_day <= :maxPrice)
                          AND (:minRating IS NULL OR t.rating >= :minRating)
                    ) sub
                    WHERE sub.distance_km <= :radiusKm
                    ORDER BY
                        CASE WHEN :sortBy = 'price_asc' THEN sub.price_per_day END ASC,
                        CASE WHEN :sortBy = 'price_desc' THEN sub.price_per_day END DESC,
                        CASE WHEN :sortBy = 'rating_desc' THEN sub.rating END DESC,
                        CASE WHEN :sortBy = 'newest' THEN sub.created_at END DESC,
                        sub.distance_km ASC
                    """,
            countQuery = """
                    SELECT COUNT(*)
                    FROM (
                        SELECT t.id AS id,
                               (6371.0 * acos(LEAST(1.0, GREATEST(-1.0,
                                   cos(radians(:lat)) * cos(radians(t.latitude)) *
                                   cos(radians(t.longitude) - radians(:lon)) +
                                   sin(radians(:lat)) * sin(radians(t.latitude))
                               )))) AS distance_km
                        FROM tools t
                        WHERE t.status = 'ACTIVE'
                          AND t.latitude IS NOT NULL
                          AND t.longitude IS NOT NULL
                          AND t.latitude BETWEEN :minLat AND :maxLat
                          AND t.longitude BETWEEN :minLon AND :maxLon
                          AND (:availableOnly = false OR t.available = true)
                          AND (:category IS NULL OR LOWER(t.category) = LOWER(:category))
                          AND (:keyword IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                               OR LOWER(t.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
                               OR LOWER(t.location) LIKE LOWER(CONCAT('%', :keyword, '%')))
                          AND (:minPrice IS NULL OR t.price_per_day >= :minPrice)
                          AND (:maxPrice IS NULL OR t.price_per_day <= :maxPrice)
                          AND (:minRating IS NULL OR t.rating >= :minRating)
                    ) sub
                    WHERE sub.distance_km <= :radiusKm
                    """,
            nativeQuery = true
    )
    Page<NearbyToolProjection> findNearbyTools(
            @Param("lat") double lat,
            @Param("lon") double lon,
            @Param("minLat") double minLat,
            @Param("maxLat") double maxLat,
            @Param("minLon") double minLon,
            @Param("maxLon") double maxLon,
            @Param("radiusKm") double radiusKm,
            @Param("availableOnly") boolean availableOnly,
            @Param("category") String category,
            @Param("keyword") String keyword,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("minRating") BigDecimal minRating,
            @Param("sortBy") String sortBy,
            Pageable pageable
    );
}
