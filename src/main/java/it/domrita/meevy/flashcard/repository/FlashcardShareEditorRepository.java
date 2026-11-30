package it.domrita.meevy.flashcard.repository;

import it.domrita.meevy.flashcard.model.FlashcardShareEditor;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FlashcardShareEditorRepository extends JpaRepository<FlashcardShareEditor, Long> {

    Optional<FlashcardShareEditor> findByShare_IdAndMembership_Id(Long shareId, Long membershipId);
    List<FlashcardShareEditor> findAllByShare_Id(Long shareId);
    boolean existsByShare_IdAndMembership_Id(Long shareId, Long membershipId);
    long deleteByShare_IdAndMembership_Id(Long shareId, Long membershipId);

}