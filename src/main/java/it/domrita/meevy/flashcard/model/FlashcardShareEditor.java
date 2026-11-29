package it.domrita.meevy.flashcard.model;
import it.domrita.meevy.group.model.GroupMembership;
import it.domrita.meevy.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity


@Table(
        name = "flashcard_share_editor",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uniquekey_flashcard_share_editor",
                        columnNames = {"flashcard_share_id", "membership_id"}
                )
        }
)


@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlashcardShareEditor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    //Condivisione della flashcard a cui si riferisce il permesso
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flashcard_share_id", nullable = false)
    private FlashcardShare share;

    //Membro del gruppo che può modificare la flashcard
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "membership_id", nullable = false)
    private GroupMembership membership;

    //Utente che ha assegnato il permesso
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "granted_by_user_id", nullable = false)
    private User grantedBy;

    //Data in cui viene assegnato il permesso
    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    //Impostiamo la data prima del salvataggio
    @PrePersist
    private void onCreate() {
        grantedAt = Instant.now();
    }

    //Assegniamo effettivamente il permesso di modifica a un membro del gruppo
    public FlashcardShareEditor(FlashcardShare share, GroupMembership membership, User grantedBy) {
        this.share = share;
        this.membership = membership;
        this.grantedBy = grantedBy;
    }
}