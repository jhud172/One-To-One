package uk.ac.cf._5.group14.One_To_One.Users;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import uk.ac.cf._5.group14.One_To_One.Membership.EmailService;
import uk.ac.cf._5.group14.One_To_One.Membership.NoOpEmailService;
import uk.ac.cf._5.group14.One_To_One.Verification.EmailVerificationService;
import uk.ac.cf._5.group14.One_To_One.Verification.EmailVerificationToken;
import uk.ac.cf._5.group14.One_To_One.Verification.EmailVerificationTokenRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailVerificationDeliveryTest {

    private final EmailVerificationTokenRepository tokens = mock(EmailVerificationTokenRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final User user = new User("synthetic@example.invalid", "Preview", "Client", "preview", "unused");

    @Test
    void disabledProviderDiscardsTheUndeliveredChallenge() {
        var service = service(new NoOpEmailService());

        assertThat(service.sendVerification(user)).isFalse();

        var token = ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokens).save(token.capture());
        verify(tokens).delete(token.getValue());
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void acceptedChallengeVerifiesThePendingAccount() {
        var mail = mock(EmailService.class);
        var service = service(mail);

        assertThat(service.sendVerification(user)).isTrue();
        var token = ArgumentCaptor.forClass(EmailVerificationToken.class);
        var code = ArgumentCaptor.forClass(String.class);
        verify(tokens).save(token.capture());
        verify(tokens, never()).delete(any(EmailVerificationToken.class));
        verify(mail).sendEmailVerification(eq(user), anyString(), code.capture(), any(Instant.class));
        assertThat(token.getValue().getCode()).isNotEqualTo(code.getValue());

        when(tokens.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.of(token.getValue()));
        assertThat(service.confirmCode(user, code.getValue())).isEmpty();
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(token.getValue().getUsedAt()).isNotNull();
    }

    private EmailVerificationService service(EmailService mail) {
        user.setId(42L);
        when(users.getReferenceById(user.getId())).thenReturn(user);
        var service = new EmailVerificationService(tokens, users, mail,
                Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost");
        return service;
    }
}
