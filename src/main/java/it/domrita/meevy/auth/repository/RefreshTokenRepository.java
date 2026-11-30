
package it.domrita.meevy.auth.repository;

import it.domrita.meevy.auth.model.RefreshToken;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import it.domrita.meevy.user.model.User;
import org.springframework.data.jpa.repository.Modifying;
import java.time.Instant;

import java.util.Optional;

/*
 * Repository delle sessioni di autenticazione.
 *
 * La ricerca con lock serve a evitare che due richieste
 * simultanee possano rinnovare lo stesso refresh token.
 */
public interface RefreshTokenRepository
        extends JpaRepository<RefreshToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT token
            FROM RefreshToken token
            WHERE token.tokenHash = :tokenHash
            """)
    Optional<RefreshToken> findByTokenHashForUpdate(
            @Param("tokenHash") String tokenHash
    );

    // Revoca tutti i refresh token ancora attivi di un utente.
    @Modifying(flushAutomatically = true)
    @Query("""
        UPDATE RefreshToken token
        SET token.revokedAt = :now
        WHERE token.user = :user
        AND token.revokedAt IS NULL
        """)
    int revokeAllByUser(
            @Param("user") User user,
            @Param("now") Instant now
    );
}
