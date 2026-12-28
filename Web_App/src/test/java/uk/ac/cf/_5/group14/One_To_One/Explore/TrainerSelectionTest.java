package uk.ac.cf._5.group14.One_To_One.Explore;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import uk.ac.cf._5.group14.One_To_One.Users.Role;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TrainerSelectionTest {
    private final UserRepository users = mock(UserRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-02-01T10:00:00Z"), ZoneOffset.UTC);
    private final TrainerSelection selection = new TrainerSelection(users, clock);
    private final MockHttpSession session = new MockHttpSession();
    private final User trainer = new User();
    private final User client = new User();

    @BeforeEach
    void setUp() {
        trainer.setId(7L);
        trainer.setEnabled(true);
        trainer.setRole(Role.TRAINER);
        trainer.setTrainerVerified(true);
        client.setEnabled(true);
        client.setRole(Role.CLIENT);
        when(users.findById(7L)).thenReturn(Optional.of(trainer));
    }

    @Test
    void refusesInvalidPrivateAndUnverifiedDestinationsAndClearsAnyOldSelection() {
        for (String value : List.of("//outside.example", "/profile", "7?next=/account", "7,8", "07",
                "0", "-7", "9999999999999999999", "11")) {
            assertThat(selection.select(session, "7")).isTrue();
            assertThat(selection.select(session, value)).isFalse();
            assertThat(selection.consume(session, client)).isEmpty();
        }
        trainer.setRole(Role.CLIENT);
        assertThat(selection.select(session, "7")).isFalse();
        trainer.setRole(Role.TRAINER);
        trainer.setTrainerVerified(false);
        assertThat(selection.select(session, "7")).isFalse();
    }

    @Test
    void selectionIsSingleUseAndCannotMoveBetweenSessionsOrRoles() {
        selection.select(session, "7");
        assertThat(selection.consume(new MockHttpSession(), client)).isEmpty();
        assertThat(selection.consume(session, trainer)).isEmpty();
        assertThat(selection.consume(session, client)).isEmpty();
        selection.select(session, "7");
        assertThat(selection.consume(session, client)).contains("/trainers/7/profile#request-trainer");
        assertThat(selection.consume(session, client)).isEmpty();
    }

    @Test
    void reviewingTheChoiceDoesNotExtendItsTwentyMinuteLifetime() {
        selection.select(session, "7");
        var later = new TrainerSelection(users, Clock.offset(clock, Duration.ofMinutes(19)));
        assertThat(later.name(session)).isPresent();
        var expired = new TrainerSelection(users, Clock.offset(clock, Duration.ofMinutes(20)));
        assertThat(expired.consume(session, client)).isEmpty();
        assertThat(selection.consume(session, client)).isEmpty();
    }

    @Test
    void unavailableTrainerCannotBeResumed() {
        selection.select(session, "7");
        trainer.setEnabled(false);
        assertThat(selection.name(session)).isEmpty();
        assertThat(selection.consume(session, client)).contains(TrainerSelection.UNAVAILABLE);
        assertThat(selection.consume(session, client)).isEmpty();
    }
}
