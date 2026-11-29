package uk.ac.ntu.eprms.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.ac.ntu.eprms.domain.BugTask;
import uk.ac.ntu.eprms.domain.FeatureTask;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.Severity;
import uk.ac.ntu.eprms.domain.TaskStatus;
import uk.ac.ntu.eprms.domain.TeamMember;
import uk.ac.ntu.eprms.persistence.ProjectRepository;
import uk.ac.ntu.eprms.persistence.TeamMemberRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EprmsServiceTest {

    private MemoryProjects projects;
    private MemoryMembers members;
    private EprmsService service;

    @BeforeEach
    void setUp() {
        projects = new MemoryProjects();
        members = new MemoryMembers();
        service = new EprmsService(projects, members);
    }

    @Test
    @DisplayName("A member who still has a task cannot be deleted")
    void cannotDeleteMemberWhoHasTasks() {
        TeamMember member = service.addMember("Ada Lovelace", "ada@ntu.ac.uk", "Developer");
        Project project = service.addProject("Website", "");
        service.addFeatureTask(project.getId(), "Home page", 2, LocalDate.of(2026, 11, 1),
                TaskStatus.TO_DO, member.getId(), "UI", Set.of());

        assertTrue(service.memberHasTasks(member.getId()));
        assertThrows(IllegalStateException.class, () -> service.deleteMember(member.getId()));
    }

    @Test
    @DisplayName("A project can be added, renamed and deleted")
    void addUpdateDeleteProject() {
        Project project = service.addProject("Website", "Client site");

        assertEquals(1, service.getProjects().size());
        assertEquals("Website", project.getName());

        service.updateProject(project.getId(), "Portal", "Reworked site");
        assertEquals("Portal", service.requireProject(project.getId()).getName());
        assertEquals("Reworked site", service.requireProject(project.getId()).getDescription());

        assertTrue(service.deleteProject(project.getId()));
        assertTrue(service.getProjects().isEmpty());
        assertFalse(service.deleteProject(project.getId()));
    }

    @Test
    @DisplayName("Feature and bug tasks can be added to a project")
    void addFeatureAndBugTasks() {
        Project project = service.addProject("Website", "");
        FeatureTask feature = service.addFeatureTask(project.getId(), "Home page", 2,
                LocalDate.of(2026, 12, 1), TaskStatus.TO_DO, null, "UI", Set.of());
        BugTask bug = service.addBugTask(project.getId(), "Crash on save", 5,
                LocalDate.of(2026, 11, 20), TaskStatus.IN_PROGRESS, null, Severity.HIGH, Set.of());

        assertEquals(2, service.requireProject(project.getId()).getTasks().size());
        assertEquals("Feature", feature.getTypeName());
        assertEquals("Bug", bug.getTypeName());
        assertEquals(2, service.allTasks().size());
    }

    @Test
    @DisplayName("A task can be updated and then deleted")
    void updateAndDeleteTask() {
        Project project = service.addProject("Website", "");
        FeatureTask feature = service.addFeatureTask(project.getId(), "Home page", 2,
                LocalDate.of(2026, 12, 1), TaskStatus.TO_DO, null, "UI", Set.of());

        FeatureTask updated = new FeatureTask(feature.getId(), "Landing page", 4,
                LocalDate.of(2026, 12, 5), TaskStatus.IN_PROGRESS, null, "Marketing", Set.of());
        service.updateTask(project.getId(), updated);

        assertEquals("Landing page", service.requireProject(project.getId()).findTask(feature.getId()).getTitle());
        assertEquals(TaskStatus.IN_PROGRESS,
                service.requireProject(project.getId()).findTask(feature.getId()).getStatus());

        assertTrue(service.deleteTask(project.getId(), feature.getId()));
        assertTrue(service.requireProject(project.getId()).getTasks().isEmpty());
    }

    @Test
    @DisplayName("Assigning a task to an unknown member is rejected")
    void rejectsUnknownAssignee() {
        Project project = service.addProject("Website", "");

        assertThrows(IllegalArgumentException.class, () ->
                service.addFeatureTask(project.getId(), "Home page", 2, LocalDate.of(2026, 12, 1),
                        TaskStatus.TO_DO, UUID.randomUUID(), "UI", Set.of()));
    }

    @Test
    @DisplayName("Updating a task that is not in the project is rejected")
    void rejectsUpdateForMissingTask() {
        Project project = service.addProject("Website", "");
        FeatureTask orphan = new FeatureTask("Orphan", 2, LocalDate.of(2026, 12, 1), "UI");

        assertThrows(IllegalArgumentException.class, () -> service.updateTask(project.getId(), orphan));
    }

    @Test
    @DisplayName("A member with no tasks can be deleted")
    void canDeleteMemberWithNoTasks() {
        TeamMember member = service.addMember("Grace Hopper", "grace@ntu.ac.uk", "Lead");

        service.deleteMember(member.getId());

        assertTrue(service.getMembers().isEmpty());
    }

    @Test
    @DisplayName("Save and load round-trip through the repository interfaces")
    void saveAndLoadRoundTrip() {
        TeamMember member = service.addMember("Ada Lovelace", "ada@ntu.ac.uk", "Developer");
        Project project = service.addProject("Website", "Client site");
        service.addFeatureTask(project.getId(), "Home page", 2, LocalDate.of(2026, 12, 1),
                TaskStatus.TO_DO, member.getId(), "UI", Set.of());
        service.save();

        EprmsService reloaded = new EprmsService(projects, members);
        reloaded.load();

        assertEquals(1, reloaded.getProjects().size());
        assertEquals(1, reloaded.getMembers().size());
        assertEquals("Website", reloaded.getProjects().get(0).getName());
        assertEquals(1, reloaded.getProjects().get(0).getTasks().size());
        assertEquals("Home page", reloaded.getProjects().get(0).getTasks().get(0).getTitle());
        assertEquals(List.of(reloaded.getProjects().get(0).getTasks().get(0)),
                reloaded.tasksForMember(member.getId()));
    }

    @Test
    @DisplayName("Looking up a missing project fails clearly")
    void missingProjectThrows() {
        assertThrows(IllegalArgumentException.class, () -> service.requireProject(UUID.randomUUID()));
    }

    private static final class MemoryProjects implements ProjectRepository {
        private List<Project> data = new ArrayList<>();

        @Override
        public void save(List<Project> projects) {
            data = new ArrayList<>(projects);
        }

        @Override
        public List<Project> load() {
            return data;
        }
    }

    private static final class MemoryMembers implements TeamMemberRepository {
        private List<TeamMember> data = new ArrayList<>();

        @Override
        public void save(List<TeamMember> members) {
            data = new ArrayList<>(members);
        }

        @Override
        public List<TeamMember> load() {
            return data;
        }
    }
}
