package fr.epita.thanos.itadaki.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "daily_nutrition_goals")
@Getter
@Setter
@NoArgsConstructor
public class DailyNutritionGoal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private double targetCalories = 2000.0;

    @Column(nullable = false)
    private double targetCarbsGrams = 250.0;

    @Column(nullable = false)
    private double targetLipidsGrams = 70.0;

    @Column(nullable = false)
    private double targetProteinsGrams = 90.0;

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}
