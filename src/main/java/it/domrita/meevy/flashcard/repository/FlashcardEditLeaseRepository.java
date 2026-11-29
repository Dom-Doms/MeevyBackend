package it.domrita.meevy.flashcard.repository;

import it.domrita.meevy.flashcard.model.FlashcardEditLease;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FlashcardEditLeaseRepository extends JpaRepository<FlashcardEditLease, Long> {

    //Cerchiamo la sessione di una flashcard controllando anche il token
    Optional<FlashcardEditLease> findByFlashcardIdAndTokenHash(Long flashcardId, String tokenHash);

}