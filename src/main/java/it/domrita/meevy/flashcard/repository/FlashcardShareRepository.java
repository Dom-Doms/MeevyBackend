package it.domrita.meevy.flashcard.repository;

import it.domrita.meevy.flashcard.model.FlashcardShare;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FlashcardShareRepository extends JpaRepository<FlashcardShare, Long> {

    Optional<FlashcardShare> findByFlashcard_IdAndGroup_Id(Long flashcardId, Long groupId);

    List<FlashcardShare> findAllByGroup_Id(Long groupId);

    List<FlashcardShare> findAllByFlashcard_Id(Long flashcardId);



    //Controlliamo se la flashcard è gia condivisa con quel gruppo
    boolean existsByFlashcard_IdAndGroup_Id(Long flashcardId, Long groupId);

    //Quando l'utente lascia il gruppo eliminiamo le sue condivisioni
    @Modifying
    @Query(value = """
            DELETE FROM flashcard_share
            WHERE group_id = :groupId
            AND shared_by_user_id = :userId
            """, nativeQuery = true)
    int deleteByGroupAndUser(
            @Param("groupId") Long groupId,
            @Param("userId") Long userId
    );
}