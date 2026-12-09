package fr.epita.thanos.itadaki.repository;

import fr.epita.thanos.itadaki.domain.DailyNutritionGoal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DailyNutritionGoalRepository extends JpaRepository<DailyNutritionGoal, Long> {

    Optional<DailyNutritionGoal> findTopByOrderByIdDesc();
}
