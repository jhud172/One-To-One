package uk.ac.cf._5.group14.One_To_One.Users;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    // A unique (trainer, gym) row supersedes the legacy gym, including explicit endings.
    String GYM_AFFILIATION_JOIN = """
        left join TrainerGymAffiliation a on a.trainerUserId = u.id and a.gymId = :gymId
        """;
    String CURRENT_AFFILIATION = "(a.status = ACTIVE or (a.id is null and u.gymId = :gymId))";
    String CURRENT_GYM_TRAINER = "u.role = TRAINER and " + CURRENT_AFFILIATION;

    // Keep the roster and its count on a single predicate. The nested HQL version
    // exhausted the hosted JVM during query validation. Both databases support
    // this scalar lookup, with ID breaking ties between simultaneous reviews.
    String GYM_ROSTER_FILTER = """
        from users u
        left join trainer_gym_affiliations a on a.trainer_user_id = u.id and a.gym_id = :gymId
        where u.role = 'TRAINER'
          and (a.status = 'ACTIVE' or (a.id is null and u.gym_id = :gymId))
          and (:verifiedOnly = false or u.trainer_verified = true)
          and (lower(concat(coalesce(u.first_name, ''), ' ', coalesce(u.last_name, ''))) like :pattern escape '!'
               or lower(u.username) like :pattern escape '!' or lower(u.email) like :pattern escape '!')
          and (:review = '' or :review = coalesce((
              select r.status from trainer_verification_requests r
              where r.gym_id = :gymId and r.trainer_user_id = u.id
              order by r.submitted_at desc, r.id desc limit 1
          ), 'NOT_SUBMITTED'))
        """;

    @Query("select count(u) from User u " + GYM_AFFILIATION_JOIN + "where " + CURRENT_GYM_TRAINER + " and (:verifiedOnly = false or u.trainerVerified = true)")
    long countCurrentGymTrainers(@Param("gymId") Long gymId, @Param("verifiedOnly") boolean verifiedOnly);

    @Query(value = "select count(*) " + GYM_ROSTER_FILTER, nativeQuery = true)
    long countGymRoster(@Param("gymId") Long gymId, @Param("pattern") String pattern, @Param("review") String review, @Param("verifiedOnly") boolean verifiedOnly);

    @Query(value = "select u.* " + GYM_ROSTER_FILTER + " order by u.first_name, u.last_name, u.id", nativeQuery = true)
    List<User> findGymRoster(@Param("gymId") Long gymId, @Param("pattern") String pattern, @Param("review") String review,
                           @Param("verifiedOnly") boolean verifiedOnly, org.springframework.data.domain.Pageable pageable);
    boolean existsByEmail(String email);
    boolean existsByUsername(String username);
    Optional<User> findByEmail(String email);
    Optional<User> findByUsername(String username);

    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);

    List<User> findByRole(Role role);

    @Query("select u from User u " + GYM_AFFILIATION_JOIN + "where u.role = :role and "
            + CURRENT_AFFILIATION + " order by u.firstName, u.id")
    List<User> findByRoleAndGymId(@Param("role") Role role, @Param("gymId") Long gymId);

    @Query("select (count(u) > 0) from User u " + GYM_AFFILIATION_JOIN
            + "where u.id = :trainerId and " + CURRENT_GYM_TRAINER)
    boolean isTrainerAffiliatedWithGym(@Param("trainerId") Long trainerId, @Param("gymId") Long gymId);

    List<User> findByRoleAndTrainerVerifiedTrue(Role role);

    List<User> findByRoleAndTrainerVerifiedTrueAndEnabledTrue(Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
