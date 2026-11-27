package uk.ac.ntu.eprms.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.ac.ntu.eprms.domain.FeatureTask;
import uk.ac.ntu.eprms.domain.Task;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DependencyServiceTest {

    private final DependencyService service = new DependencyService();

    @Test
    @DisplayName("A task is ordered after the task it depends on")
    void ordersPrerequisitesFirst() {
        FeatureTask design = task("Design");
        FeatureTask build = task("Build");
        build.setDependsOn(Set.of(design.getId()));

        List<Task> order = service.workingOrder(List.of(build, design));

        assertEquals(List.of(design, build), order);
    }

    @Test
    @DisplayName("A longer chain keeps every prerequisite ahead of its dependents")
    void ordersAThreeStepChain() {
        FeatureTask design = task("Design");
        FeatureTask build = task("Build");
        FeatureTask deploy = task("Deploy");
        build.setDependsOn(Set.of(design.getId()));
        deploy.setDependsOn(Set.of(build.getId()));

        List<Task> order = service.workingOrder(List.of(deploy, build, design));

        assertEquals(List.of(design, build, deploy), order);
    }

    @Test
    @DisplayName("Two tasks can share the same prerequisite")
    void sharedPrerequisiteComesFirst() {
        FeatureTask design = task("Design");
        FeatureTask api = task("API");
        FeatureTask ui = task("UI");
        api.setDependsOn(Set.of(design.getId()));
        ui.setDependsOn(Set.of(design.getId()));

        List<Task> order = service.workingOrder(List.of(api, ui, design));

        assertEquals(design, order.get(0));
        assertTrue(order.contains(api));
        assertTrue(order.contains(ui));
        assertEquals(3, order.size());
    }

    @Test
    @DisplayName("A dependency on a missing task is ignored")
    void missingDependencyIsIgnored() {
        FeatureTask alone = task("Alone");
        alone.setDependsOn(Set.of(UUID.randomUUID()));

        assertEquals(List.of(alone), service.workingOrder(List.of(alone)));
    }

    @Test
    @DisplayName("A dependency loop is reported")
    void cycleThrows() {
        FeatureTask first = task("First");
        FeatureTask second = task("Second");
        first.setDependsOn(Set.of(second.getId()));
        second.setDependsOn(Set.of(first.getId()));

        assertThrows(CircularDependencyException.class,
                () -> service.workingOrder(List.of(first, second)));
    }

    @Test
    @DisplayName("A three-task loop is also rejected")
    void longerCycleThrows() {
        FeatureTask a = task("A");
        FeatureTask b = task("B");
        FeatureTask c = task("C");
        a.setDependsOn(Set.of(c.getId()));
        b.setDependsOn(Set.of(a.getId()));
        c.setDependsOn(Set.of(b.getId()));

        assertThrows(CircularDependencyException.class,
                () -> service.workingOrder(List.of(a, b, c)));
    }

    @Test
    @DisplayName("A task cannot depend on itself")
    void selfDependencyThrows() {
        FeatureTask task = task("Alone");
        task.setDependsOn(Set.of(task.getId()));

        assertThrows(CircularDependencyException.class, () -> service.workingOrder(List.of(task)));
    }

    @Test
    @DisplayName("No tasks produces an empty working order")
    void emptyList() {
        assertTrue(service.workingOrder(List.of()).isEmpty());
    }

    private static FeatureTask task(String title) {
        return new FeatureTask(title, 2, LocalDate.of(2026, 11, 1), "General");
    }
}
