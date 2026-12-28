package uk.ac.cf._5.group14.One_To_One.Explore;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import uk.ac.cf._5.group14.One_To_One.Users.Role;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** A short-lived choice of public profile, never a URL or an instruction to send a request. */
@Component
public class TrainerSelection {
    public static final String UNAVAILABLE = "/explore?coachUnavailable=1";
    private static final String TRAINER_ID = "selectedPublicTrainerId";
    private static final String EXPIRES_AT = "selectedPublicTrainerExpiry";
    private static final Duration LIFETIME = Duration.ofMinutes(20);

    private final UserRepository users;
    private final Clock clock;

    public TrainerSelection(UserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    public boolean select(HttpSession session, String value) {
        clear(session);
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) {
            return false;
        }
        long id;
        try {
            id = Long.parseLong(value);
        } catch (NumberFormatException overflow) {
            return false;
        }
        if (listedTrainer(id).isEmpty()) {
            return false;
        }
        session.setAttribute(TRAINER_ID, id);
        session.setAttribute(EXPIRES_AT, clock.instant().plus(LIFETIME));
        return true;
    }

    public Optional<String> name(HttpSession session) {
        return selectedId(session).flatMap(this::listedTrainer).map(User::getFullName);
    }

    public Optional<String> consume(HttpSession session, User user) {
        Optional<Long> id = selectedId(session);
        if (id.isEmpty()) {
            return Optional.empty();
        }
        clear(session);
        if (user == null || user.getRole() != Role.CLIENT || !user.isEnabled()) {
            return Optional.empty();
        }
        // Recheck the listing after authentication. The trainer may have become unavailable.
        return Optional.of(listedTrainer(id.get())
                .map(trainer -> "/trainers/" + trainer.getId() + "/profile#request-trainer")
                .orElse(UNAVAILABLE));
    }

    private Optional<Long> selectedId(HttpSession session) {
        if (session == null || !(session.getAttribute(TRAINER_ID) instanceof Long id)) {
            return Optional.empty();
        }
        if (!(session.getAttribute(EXPIRES_AT) instanceof Instant limit) || !clock.instant().isBefore(limit)) {
            clear(session);
            return Optional.empty();
        }
        return Optional.of(id);
    }

    private Optional<User> listedTrainer(Long id) {
        return users.findById(id).filter(user ->
                user.getRole() == Role.TRAINER && user.isEnabled() && user.isTrainerVerified());
    }

    private void clear(HttpSession session) {
        session.removeAttribute(TRAINER_ID);
        session.removeAttribute(EXPIRES_AT);
    }
}
