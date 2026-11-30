package it.domrita.meevy.flashcard.model;
import it.domrita.meevy.user.model.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity
@Table(
        name = "flashcard_edit_lease",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uniquekey_flashcard_lease_token",
                        columnNames = "token_hash"
                )
        }
)

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlashcardEditLease {

    //Ogni flashcard può avere una e una sola sessione di modifica
    @Id
    @Column(name = "flashcard_id")
    private Long flashcardId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flashcard_id", nullable = false)
    private Flashcard flashcard;

    //Utente che sta modificando la flashcard
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "editor_user_id", nullable = false)
    private User editor;

    //Permesso utilizzato dall'editor, NULL se modifica il proprietario
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "share_editor_id")
    private FlashcardShareEditor shareEditor;

    //Token della sessione salvato sotto forma di hash
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    //Data di inizio e scadenza della sessione
    @Column(name = "acquired_at", nullable = false)
    private Instant acquiredAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    //Creazioen di una nuova sessione di modifica
    public FlashcardEditLease(
            Flashcard flashcard,
            User editor,
            FlashcardShareEditor shareEditor,
            String tokenHash,
            Instant now,
            Instant expiresAt
    ) {
        this.flashcard = flashcard;
        setSession(editor, shareEditor, tokenHash, now, expiresAt);
    }

    //Controllo se la sessione è scaduta
    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }

    //Una sessione scaduta può essere presa da un altro utente
    public void replace(
            User editor,
            FlashcardShareEditor shareEditor,
            String tokenHash,
            Instant now,
            Instant expiresAt
    ) {
        if (!isExpired(now)) {
            throw new IllegalStateException("La flashcard è già in modifica");
        }

        setSession(editor, shareEditor, tokenHash, now, expiresAt);
    }

    //Prolunghiamo la sessione se è ancora attiva
    public void renew(Instant now, Instant expiresAt) {
        if (isExpired(now)) {
            throw new IllegalStateException("La sessione è scaduta");
        }

        if (!expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("Scadenza non valida");
        }

        this.expiresAt = expiresAt;
    }

    //Impostazione dei dati della sessione
    private void setSession(
            User editor,
            FlashcardShareEditor shareEditor,
            String tokenHash,
            Instant now,
            Instant expiresAt
    ) {
        if (!expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("Scadenza non valida");
        }

        this.editor = editor;
        this.shareEditor = shareEditor;
        this.tokenHash = tokenHash;
        this.acquiredAt = now;
        this.expiresAt = expiresAt;
    }
}