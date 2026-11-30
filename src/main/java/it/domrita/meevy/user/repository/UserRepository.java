package it.domrita.meevy.user.repository;
import it.domrita.meevy.user.role.AccountStatus;

import it.domrita.meevy.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import it.domrita.meevy.user.role.PlatformRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>  {
    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);

    // Cerca gli utenti in base al ruolo e al testo inserito.
// La paginazione evita di recuperare tutti gli account insieme.
    @Query("""
        SELECT u
        FROM User u
        WHERE u.platformRole = :role
        AND (
            :search = ''
            OR LOWER(u.email) LIKE CONCAT('%', :search, '%')
            OR LOWER(u.firstName) LIKE CONCAT('%', :search, '%')
            OR LOWER(u.lastName) LIKE CONCAT('%', :search, '%')
        )
        """)
    Page<User> searchUsers(
            @Param("role") PlatformRole role,
            @Param("search") String search,
            Pageable pageable
    );

    // Conta gli utenti appartenenti a uno specifico ruolo.
    long countByPlatformRole(PlatformRole role);

    // Conta gli utenti in base al ruolo e allo stato dell'account.
    long countByPlatformRoleAndAccountStatus(
            PlatformRole role,
            AccountStatus accountStatus
    );
}
