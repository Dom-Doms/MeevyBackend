package it.domrita.meevy.flashcard.model;
import it.domrita.meevy.group.model.StudyGroup;
import it.domrita.meevy.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity

@Table(
        name = "flashcard_share",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uniquekey_flashcardshare_group",
                        columnNames = {"flashcard_id", "group_id"}
                )
        }
)


@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlashcardShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    //Flashcard condivisa, senza crearne una copia
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flashcard_id", nullable = false)
    private Flashcard flashcard;

    //Gruppo che ricevente
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudyGroup group;

    //Utente proprietario della flashcard
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shared_by_user_id", nullable = false)
    private User sharedBy;

    //Data in cui la flashcard è stata condivisa
    @Column(name = "shared_at", nullable = false, updatable = false)
    private Instant sharedAt;

    //Data della condivisione
    @PrePersist
    private void onCreate() {
        sharedAt = Instant.now();
    }

    //Collegamento della flashcard al gruppo
    public FlashcardShare(Flashcard flashcard, StudyGroup group, User sharedBy) {
        this.flashcard = flashcard;
        this.group = group;
        this.sharedBy = sharedBy;
    }
}