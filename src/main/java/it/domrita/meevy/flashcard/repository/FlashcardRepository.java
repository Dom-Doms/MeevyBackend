package it.domrita.meevy.flashcard.repository;
import it.domrita.meevy.flashcard.model.Flashcard;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface FlashcardRepository extends JpaRepository<Flashcard, Long> {


    List<Flashcard> findAllByUser_IdOrderByIdAsc(Long userId);

    List<Flashcard> findAllByUser_IdAndSubject_IdOrderByIdAsc(Long userId, Long subjectId);

    Optional<Flashcard> findByIdAndUser_Id(Long id, Long userId);

    //Blocchiamo la flashcard mentre viene gestita una modifica
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Flashcard f WHERE f.id = :id")
    Optional<Flashcard> findByIdForUpdate(@Param("id") Long id);

}





