package it.domrita.meevy.admin.service;

import it.domrita.meevy.admin.dto.AdminStatsResponse;
import it.domrita.meevy.admin.dto.AdminUserResponse;
import it.domrita.meevy.admin.dto.AdminUsersPageResponse;
import it.domrita.meevy.auth.repository.CurrentUserIdProvider;
import it.domrita.meevy.auth.repository.RefreshTokenRepository;
import it.domrita.meevy.user.role.AccountStatus;
import it.domrita.meevy.user.role.PlatformRole;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CurrentUserIdProvider currentUserIdProvider;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @InjectMocks
    private AdminService adminService;

    // Fixture sintetiche: nessun database e nessuna autenticazione reale.
    private static User user(long id, PlatformRole role, AccountStatus status) {
        User user = new User(
                "utente" + id + "@example.com",
                "hash-di-prova",
                "Rita",
                "Rossi"
        );
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "platformRole", role);
        ReflectionTestUtils.setField(user, "accountStatus", status);
        ReflectionTestUtils.setField(
                user, "createdAt", Instant.parse("2026-11-01T10:00:00Z")
        );
        return user;
    }

    private void givenCurrentUser(User current) {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(current.getId());
        when(userRepository.findById(current.getId()))
                .thenReturn(Optional.of(current));
    }

    private void givenActiveAdmin() {
        givenCurrentUser(user(1L, PlatformRole.ADMIN, AccountStatus.ACTIVE));
    }

    @Test
    void statisticheContanoSoloGliUtentiESeparanoGliStati() {
        givenActiveAdmin();
        when(userRepository.countByPlatformRole(PlatformRole.USER)).thenReturn(20L);
        when(userRepository.countByPlatformRoleAndAccountStatus(
                PlatformRole.USER, AccountStatus.ACTIVE)).thenReturn(15L);
        when(userRepository.countByPlatformRoleAndAccountStatus(
                PlatformRole.USER, AccountStatus.BANNED)).thenReturn(3L);
        when(userRepository.countByPlatformRoleAndAccountStatus(
                PlatformRole.USER, AccountStatus.SUSPENDED)).thenReturn(2L);

        AdminStatsResponse response = adminService.getStats();

        assertEquals(20L, response.registeredUsers());
        assertEquals(15L, response.activeUsers());
        assertEquals(3L, response.bannedUsers());
        assertEquals(2L, response.suspendedUsers());
    }

    @Test
    void ricercaNormalizzaIlTestoEImpostaLaPaginazione() {
        givenActiveAdmin();
        User rita = user(42L, PlatformRole.USER, AccountStatus.ACTIVE);
        Page<User> page = new PageImpl<>(
                List.of(rita), PageRequest.of(0, 10), 1
        );
        when(userRepository.searchUsers(
                eq(PlatformRole.USER), eq("rita"), any(Pageable.class)
        )).thenReturn(page);

        AdminUsersPageResponse response =
                adminService.searchUsers("  RiTa  ", 0, 10);

        assertEquals(1, response.users().size());
        AdminUserResponse found = response.users().get(0);
        assertEquals(42L, found.id());
        assertEquals("utente42@example.com", found.email());
        assertEquals(AccountStatus.ACTIVE, found.accountStatus());
        assertEquals(1L, response.totalElements());
        assertEquals(1, response.totalPages());
        assertEquals(0, response.page());
        assertEquals(10, response.size());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).searchUsers(
                eq(PlatformRole.USER), eq("rita"), captor.capture()
        );
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(10, captor.getValue().getPageSize());
        assertEquals(
                Sort.Direction.DESC,
                captor.getValue().getSort().getOrderFor("createdAt").getDirection()
        );
    }

    @Test
    void ricercaVuotaRestituiscePaginaVuota() {
        givenActiveAdmin();
        when(userRepository.searchUsers(
                eq(PlatformRole.USER), eq(""), any(Pageable.class)
        )).thenReturn(Page.empty(PageRequest.of(0, 10)));

        AdminUsersPageResponse response = adminService.searchUsers(null, 0, 10);

        assertTrue(response.users().isEmpty());
        assertEquals(0, response.totalElements());
    }

    @ParameterizedTest
    @CsvSource({"-1,10", "0,0", "0,51"})
    void ricercaRifiutaPaginazioneNonValida(int page, int size) {
        givenActiveAdmin();

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> adminService.searchUsers("rita", page, size)
        );

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(userRepository, never()).searchUsers(any(), any(), any());
    }

    @Test
    void utenteNormaleNonPuoAccedereAlleStatistiche() {
        givenCurrentUser(user(1L, PlatformRole.USER, AccountStatus.ACTIVE));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class, adminService::getStats
        );

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(userRepository, never()).countByPlatformRole(any());
    }

    @Test
    void amministratoreNonAttivoNonPuoCercareUtenti() {
        givenCurrentUser(user(1L, PlatformRole.ADMIN, AccountStatus.BANNED));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> adminService.searchUsers("", 0, 10)
        );

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(userRepository, never()).searchUsers(any(), any(), any());
    }

    @Test
    void amministratoreNonPresenteNonPuoAccedere() {
        when(currentUserIdProvider.getCurrentUserId()).thenReturn(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class, adminService::getStats
        );

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
    }

    @Test
    void banCambiaLoStatoERevocaTuttiIRefreshToken() {
        givenActiveAdmin();
        User target = user(42L, PlatformRole.USER, AccountStatus.ACTIVE);
        when(userRepository.findById(42L)).thenReturn(Optional.of(target));

        AdminUserResponse response = adminService.updateUserStatus(
                42L, AccountStatus.BANNED
        );

        assertEquals(AccountStatus.BANNED, target.getAccountStatus());
        assertEquals(AccountStatus.BANNED, response.accountStatus());
        verify(refreshTokenRepository).revokeAllByUser(eq(target), any(Instant.class));
    }

    @Test
    void banRipetutoRestaIdempotente() {
        givenActiveAdmin();
        User target = user(42L, PlatformRole.USER, AccountStatus.BANNED);
        when(userRepository.findById(42L)).thenReturn(Optional.of(target));

        AdminUserResponse response = adminService.updateUserStatus(
                42L, AccountStatus.BANNED
        );

        assertEquals(AccountStatus.BANNED, response.accountStatus());
        verify(refreshTokenRepository).revokeAllByUser(eq(target), any(Instant.class));
    }

    @Test
    void unbanRiattivaSenzaCreareSessioni() {
        givenActiveAdmin();
        User target = user(42L, PlatformRole.USER, AccountStatus.BANNED);
        when(userRepository.findById(42L)).thenReturn(Optional.of(target));

        AdminUserResponse response = adminService.updateUserStatus(
                42L, AccountStatus.ACTIVE
        );

        assertEquals(AccountStatus.ACTIVE, target.getAccountStatus());
        assertEquals(AccountStatus.ACTIVE, response.accountStatus());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    void banDiUnAmministratoreEProibito() {
        givenActiveAdmin();
        User otherAdmin = user(42L, PlatformRole.ADMIN, AccountStatus.ACTIVE);
        when(userRepository.findById(42L)).thenReturn(Optional.of(otherAdmin));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> adminService.updateUserStatus(42L, AccountStatus.BANNED)
        );

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        assertEquals(AccountStatus.ACTIVE, otherAdmin.getAccountStatus());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    void amministratoreNonPuoBannareSeStesso() {
        User currentAdmin = user(1L, PlatformRole.ADMIN, AccountStatus.ACTIVE);
        givenCurrentUser(currentAdmin);

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> adminService.updateUserStatus(1L, AccountStatus.BANNED)
        );

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        assertEquals(AccountStatus.ACTIVE, currentAdmin.getAccountStatus());
    }

    @Test
    void accountSospesoNonPuoEssereModificato() {
        givenActiveAdmin();
        User target = user(42L, PlatformRole.USER, AccountStatus.SUSPENDED);
        when(userRepository.findById(42L)).thenReturn(Optional.of(target));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> adminService.updateUserStatus(42L, AccountStatus.ACTIVE)
        );

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(AccountStatus.SUSPENDED, target.getAccountStatus());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    void idUtenteInesistenteRestituisce404() {
        givenActiveAdmin();
        when(userRepository.findById(42L)).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> adminService.updateUserStatus(42L, AccountStatus.BANNED)
        );

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void statoNonConsentitoONulloRestituisce400() {
        givenActiveAdmin();

        ResponseStatusException suspended = assertThrows(
                ResponseStatusException.class,
                () -> adminService.updateUserStatus(42L, AccountStatus.SUSPENDED)
        );
        ResponseStatusException missing = assertThrows(
                ResponseStatusException.class,
                () -> adminService.updateUserStatus(42L, null)
        );

        assertEquals(HttpStatus.BAD_REQUEST, suspended.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        verify(userRepository, never()).findById(42L);
    }
}
