package fr.epita.thanos.itadaki.repository;

import fr.epita.thanos.itadaki.domain.MealEntry;
import fr.epita.thanos.itadaki.domain.MealType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MealEntryRepository extends JpaRepository<MealEntry, Long> {

    @EntityGraph(attributePaths = "analyses")
    Optional<MealEntry> findWithAnalysesById(Long id);

    @EntityGraph(attributePaths = "analyses")
    @Query("""
            SELECT DISTINCT m FROM MealEntry m
            WHERE (:fromDate IS NULL OR m.consumedAt >= :fromDate)
              AND (:toDateExclusive IS NULL OR m.consumedAt < :toDateExclusive)
              AND (:mealType IS NULL OR m.mealType = :mealType)
            ORDER BY m.consumedAt DESC
            """)
    List<MealEntry> findFilteredWithAnalyses(
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDateExclusive") LocalDateTime toDateExclusive,
            @Param("mealType") MealType mealType
    );

    @EntityGraph(attributePaths = "analyses")
    @Query("""
            SELECT DISTINCT m FROM MealEntry m
            WHERE m.consumedAt >= :start
              AND m.consumedAt < :endExclusive
            ORDER BY m.consumedAt ASC
            """)
    List<MealEntry> findInRangeWithAnalyses(
            @Param("start") LocalDateTime start,
            @Param("endExclusive") LocalDateTime endExclusive
    );
}
