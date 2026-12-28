package uk.ac.cf._5.group14.One_To_One.testsupport;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import uk.ac.cf._5.group14.One_To_One.WorkoutTemplate.WorkoutDisplayConfig;
import uk.ac.cf._5.group14.One_To_One.WorkoutTemplate.WorkoutTemplateService;

/** Completes MVC slices that discover the workout display controller advice. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(WorkoutDisplayConfig.class)
@MockitoBean(types = WorkoutTemplateService.class)
public @interface WithWorkoutDisplayAdvice {
}
