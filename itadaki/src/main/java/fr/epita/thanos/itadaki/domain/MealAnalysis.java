package fr.epita.thanos.itadaki.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "meal_analyses")
@Getter
@Setter
@NoArgsConstructor
public class MealAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meal_entry_id", nullable = false)
    private MealEntry mealEntry;

    @Column(nullable = false)
    private int attemptNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AnalysisSource source;

    @Column(nullable = false, length = 255)
    private String dishName;

    @Column(length = 2000)
    private String ingredients;

    @Column(nullable = false)
    private double carbohydratesGrams;

    @Column(nullable = false)
    private double lipidsGrams;

    @Column(nullable = false)
    private double proteinsGrams;

    @Column(nullable = false)
    private double calories;

    private Integer healthScore;

    @Column(length = 2000)
    private String nutritionAdvice;

    @Column(length = 1000)
    private String userFeedback;

    @Column(length = 120)
    private String modelName;

    @Column(length = 4000)
    private String rawAiResponse;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}
