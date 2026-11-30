package it.domrita.meevy.subject.repository;
import it.domrita.meevy.subject.dto.SubjectProgressResponse;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import it.domrita.meevy.subject.model.Subject;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;



public interface SubjectRepository
            extends JpaRepository<Subject, Long> {

    //Recupera tutte le materie di un utente
    List<Subject> findAllByUser_IdOrderByIdAsc(Long userId);


    //Cerca una materia con quel Id, ma solo se appartiene all'utente indicato
    Optional<Subject> findByIdAndUser_Id(Long id, Long userId);

    // Recupera il numero totale di attività e quelle completate
    // per ogni materia appartenente all'utente.
    @Query("""
        SELECT new it.domrita.meevy.subject.dto.SubjectProgressResponse(
            s.id,
            COUNT(i.id),
            SUM(CASE WHEN i.completed = true THEN 1L ELSE 0L END)
        )
        FROM Subject s
        LEFT JOIN Checklist c ON c.subject = s
        LEFT JOIN ChecklistItem i ON i.checklist = c
        WHERE s.user.id = :userId
        GROUP BY s.id
        ORDER BY s.id ASC
        """)
    List<SubjectProgressResponse> findProgressByUserId(
            @Param("userId") Long userId
    );
}
