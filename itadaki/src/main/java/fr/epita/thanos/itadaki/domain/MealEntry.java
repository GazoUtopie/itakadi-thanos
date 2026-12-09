package fr.epita.thanos.itadaki.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Entity
@Table(name = "meal_entries")
@Getter
@Setter
@NoArgsConstructor
public class MealEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Lob
    @Column(nullable = false)
    private byte[] imageData;

    @Column(nullable = false, length = 100)
    private String imageContentType;

    @Column(length = 255)
    private String originalFilename;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MealType mealType;

    @Column(nullable = false)
    private LocalDateTime consumedAt;

    @Column(length = 1000)
    private String notes;

    @OneToMany(mappedBy = "mealEntry", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("attemptNumber ASC")
    private List<MealAnalysis> analyses = new ArrayList<>();

    public void addAnalysis(MealAnalysis analysis) {
        analysis.setMealEntry(this);
        this.analyses.add(analysis);
    }

    public Optional<MealAnalysis> getCurrentAnalysis() {
        return analyses.stream()
                .max(Comparator.comparingInt(MealAnalysis::getAttemptNumber));
    }

    public int nextAttemptNumber() {
        return analyses.stream()
                .mapToInt(MealAnalysis::getAttemptNumber)
                .max()
                .orElse(0) + 1;
    }
}
