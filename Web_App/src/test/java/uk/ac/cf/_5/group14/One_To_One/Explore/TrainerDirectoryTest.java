package uk.ac.cf._5.group14.One_To_One.Explore;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import uk.ac.cf._5.group14.One_To_One.Reviews.TrainerReviewRepository;
import uk.ac.cf._5.group14.One_To_One.TrainerProfile.TrainerProfile;
import uk.ac.cf._5.group14.One_To_One.TrainerProfile.TrainerProfileRepository;
import uk.ac.cf._5.group14.One_To_One.Users.Role;
import uk.ac.cf._5.group14.One_To_One.Users.User;
import uk.ac.cf._5.group14.One_To_One.Users.UserRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TrainerDirectoryTest {
    private final UserRepository users = mock(UserRepository.class);
    private final TrainerProfileRepository profiles = mock(TrainerProfileRepository.class);
    private final TrainerReviewRepository reviews = mock(TrainerReviewRepository.class);
    private final ExploreController controller = new ExploreController(users, profiles, reviews);

    @Test
    void comparisonUsesOnlyListedTrainersAndSurvivesAnEmptyFilterWithBoundedReads() {
        var ids = List.of(1L, 2L, 3L, 4L);
        var trainers = ids.stream().map(id -> {
            var user = mock(User.class);
            when(user.getId()).thenReturn(id);
            when(user.getFullName()).thenReturn("Coach " + id);
            return user;
        }).toList();
        when(users.findByRoleAndTrainerVerifiedTrueAndEnabledTrue(Role.TRAINER)).thenReturn(trainers);
        var profile = new TrainerProfile(2L);
        profile.setSpecializations("Strength coaching, Mobility");
        when(profiles.findByUserIdIn(ids)).thenReturn(List.of(profile));
        var model = new ExtendedModelMap();

        controller.explore("No matches", null, null, null, null, "rating",
                List.of(99L, 2L, 2L, 3L, 1L, 4L), model);

        assertThat(model.get("resultCount")).isEqualTo(0);
        assertThat(model.get("compareIds")).isEqualTo(List.of(2L, 3L, 1L));
        assertThat(model.get("availableTags")).isEqualTo(java.util.Set.of("Strength coaching", "Mobility"));
        verify(profiles).findByUserIdIn(ids);
        verify(reviews).directoryRatings(ids);
        verifyNoMoreInteractions(profiles, reviews);
    }

    @Test
    void emptyDirectoryIgnoresUnlistedIdsAndSkipsEmptyQueries() {
        var model = new ExtendedModelMap();
        controller.explore(null, null, null, null, null, "recommended", List.of(1L), model);
        assertThat(model.get("comparison")).isEqualTo(List.of());
        verifyNoInteractions(profiles, reviews);
    }
}
