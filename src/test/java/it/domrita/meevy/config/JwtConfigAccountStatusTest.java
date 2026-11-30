package it.domrita.meevy.config;

import it.domrita.meevy.user.role.AccountStatus;
import it.domrita.meevy.user.model.User;
import it.domrita.meevy.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtConfigAccountStatusTest {

    private static final String ISSUER = "meevy-test";

    @Mock
    private UserRepository userRepository;

    private JwtConfig config;
    private JwtEncoder encoder;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() {
        config = new JwtConfig();
        SecretKey secret = new SecretKeySpec(
                "0123456789abcdef0123456789abcdef"
                        .getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        encoder = config.jwtEncoder(secret);
        // Usa il decoder completo, incluso il controllo dello stato nel DB.
        decoder = config.jwtDecoder(secret, ISSUER, userRepository);
    }

    private String signedToken(
            String subject,
            String issuer,
            Instant issuedAt,
            Instant expiresAt
    ) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }

    private String validToken(String subject) {
        Instant now = Instant.now();
        return signedToken(subject, ISSUER, now, now.plusSeconds(600));
    }

    private void givenAccountStatus(AccountStatus status) {
        User user = mock(User.class);
        when(user.getAccountStatus()).thenReturn(status);
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
    }

    @Test
    void accountAttivoConJwtValidoVieneAccettato() {
        givenAccountStatus(AccountStatus.ACTIVE);

        Jwt decoded = decoder.decode(validToken("42"));

        assertEquals("42", decoded.getSubject());
        verify(userRepository).findById(42L);
    }

    @Test
    void accountBannatoConJwtAncoraValidoVieneRifiutato() {
        givenAccountStatus(AccountStatus.BANNED);

        assertThrows(JwtException.class, () -> decoder.decode(validToken("42")));
    }

    @Test
    void accountSospesoVieneRifiutato() {
        givenAccountStatus(AccountStatus.SUSPENDED);

        assertThrows(JwtException.class, () -> decoder.decode(validToken("42")));
    }

    @Test
    void accountCancellatoVieneRifiutato() {
        when(userRepository.findById(42L)).thenReturn(Optional.empty());

        assertThrows(JwtException.class, () -> decoder.decode(validToken("42")));
    }

    @Test
    void subjectNonNumericoVieneRifiutato() {
        assertThrows(JwtException.class, () -> decoder.decode(validToken("abc")));

        verifyNoInteractions(userRepository);
    }

    @Test
    void issuerErratoRestaRifiutatoAncheSeUtenteAttivo() {
        // Lenient: il decoder può interrompere la catena alla prima invalidità.
        User user = mock(User.class);
        lenient().when(user.getAccountStatus()).thenReturn(AccountStatus.ACTIVE);
        lenient().when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        Instant now = Instant.now();
        String token = signedToken(
                "42", "issuer-non-valido", now, now.plusSeconds(600)
        );

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void tokenScadutoRestaRifiutatoAncheSeUtenteAttivo() {
        User user = mock(User.class);
        lenient().when(user.getAccountStatus()).thenReturn(AccountStatus.ACTIVE);
        lenient().when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        Instant now = Instant.now();
        String token = signedToken(
                "42", ISSUER, now.minusSeconds(7200), now.minusSeconds(3600)
        );

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void chiaveJwtTroppoCortaVieneRifiutata() {
        String weakKey = Base64.getEncoder()
                .encodeToString(new byte[16]);

        assertThrows(
                IllegalStateException.class,
                () -> config.jwtSecretKey(weakKey)
        );
    }
}
