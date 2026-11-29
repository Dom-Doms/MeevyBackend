package it.domrita.meevy.admin.service;

import it.domrita.meevy.admin.dto.AdminUserResponse;
import it.domrita.meevy.admin.dto.AdminUsersPageResponse;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.role.AccountStatus;
import it.domrita.meevy.role.PlatformRole;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
import it.domrita.meevy.admin.dto.AdminStatsResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final CurrentUserIdProvider currentUserIdProvider;

    // Verifica che l'utente autenticato sia un amministratore attivo.
    private void requireActiveAdmin() {

        Long currentUserId = currentUserIdProvider.getCurrentUserId();

        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Accesso riservato agli amministratori."
                ));

        if (currentUser.getPlatformRole() != PlatformRole.ADMIN
                || currentUser.getAccountStatus() != AccountStatus.ACTIVE) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Accesso riservato agli amministratori attivi."
            );
        }
    }

    // Cerca gli utenti registrati applicando la paginazione.
    @Transactional(readOnly = true)
    public AdminUsersPageResponse searchUsers(
            String query,
            int page,
            int size
    ) {

        requireActiveAdmin();

        // Controlliamo i parametri di paginazione.
        if (page < 0 || size < 1 || size > 50) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Parametri di paginazione non validi."
            );
        }

        // Normalizziamo il testo per effettuare una ricerca
        // indipendente dalle maiuscole e minuscole.
        String search = query == null
                ? ""
                : query.trim().toLowerCase(Locale.ROOT);

        // Ordiniamo gli utenti per data di registrazione.
        PageRequest pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        // Cerchiamo soltanto gli utenti normali.
        Page<User> result = userRepository.searchUsers(
                PlatformRole.USER,
                search,
                pageable
        );

        // Convertiamo le Entity nei DTO destinati al frontend.
        List<AdminUserResponse> users = result.getContent()
                .stream()
                .map(user -> new AdminUserResponse(
                        user.getId(),
                        user.getEmail(),
                        user.getFirstName(),
                        user.getLastName(),
                        user.getAccountStatus(),
                        user.getCreatedAt()
                ))
                .toList();

        return new AdminUsersPageResponse(
                users,
                result.getTotalElements(),
                result.getTotalPages(),
                result.getNumber(),
                result.getSize()
        );
    }
    // Restituisce le statistiche degli utenti registrati.
    @Transactional(readOnly = true)
    public AdminStatsResponse getStats() {

        requireActiveAdmin();

        // Consideriamo soltanto gli account USER,
        // escludendo gli amministratori dalle statistiche.
        long registeredUsers = userRepository.countByPlatformRole(
                PlatformRole.USER
        );

        long activeUsers = userRepository.countByPlatformRoleAndAccountStatus(
                PlatformRole.USER,
                AccountStatus.ACTIVE
        );

        long bannedUsers = userRepository.countByPlatformRoleAndAccountStatus(
                PlatformRole.USER,
                AccountStatus.BANNED
        );

        long suspendedUsers = userRepository.countByPlatformRoleAndAccountStatus(
                PlatformRole.USER,
                AccountStatus.SUSPENDED
        );

        return new AdminStatsResponse(
                registeredUsers,
                activeUsers,
                bannedUsers,
                suspendedUsers
        );
    }
}