package uk.ac.ntu.eprms.ui;

import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.Task;
import uk.ac.ntu.eprms.domain.TaskStatus;
import uk.ac.ntu.eprms.service.CircularDependencyException;
import uk.ac.ntu.eprms.service.EarliestDueDateStrategy;
import uk.ac.ntu.eprms.service.HighestPriorityStrategy;
import uk.ac.ntu.eprms.service.PrioritisationStrategy;

import java.util.ArrayList;
import java.util.List;

/**
 * Ranked list of tasks that are not done. The ranking strategy can be changed
 * without reloading the window.
 */
public final class NextTasksController {

    private final Workspace workspace;
    private final ListView<Line> list = new ListView<>();
    private final Label note = new Label();
    private final ComboBox<String> projectFilter = new ComboBox<>();
    private final ToggleGroup group = new ToggleGroup();
    private final RadioButton byDate = new RadioButton("By due date");
    private final RadioButton byPriority = new RadioButton("By priority");
    private final RadioButton byDependency = new RadioButton("By dependency order");
    private final VBox root = new VBox(10);
    /** True while rebuilding the project combo so setValue does not re-enter refresh. */
    private boolean updatingFilter;

    public NextTasksController(Workspace workspace) {
        this.workspace = workspace;
        byDate.setToggleGroup(group);
        byPriority.setToggleGroup(group);
        byDependency.setToggleGroup(group);
        byDate.setSelected(true);
        group.selectedToggleProperty().addListener((obs, old, value) -> {
            if (!updatingFilter) {
                reloadList();
            }
        });
        projectFilter.setPrefWidth(180);
        projectFilter.setOnAction(event -> {
            if (!updatingFilter) {
                reloadList();
            }
        });

        Label heading = new Label("What to do next");
        heading.getStyleClass().add("section-title");
        note.getStyleClass().add("hint");
        Label projectLabel = new Label("Project");
        HBox projectRow = new HBox(8, projectLabel, projectFilter);
        projectRow.getStyleClass().add("toolbar");
        HBox toggles = new HBox(16, byDate, byPriority, byDependency);
        list.setPlaceholder(new Label("No open tasks."));
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(Line line, boolean empty) {
                super.updateItem(line, empty);
                getStyleClass().remove("overdue-row");
                if (empty || line == null) {
                    setText(null);
                    return;
                }
                setText(line.text);
                if (line.overdue) {
                    getStyleClass().add("overdue-row");
                }
            }
        });
        VBox.setVgrow(list, Priority.ALWAYS);
        root.getChildren().addAll(heading, projectRow, toggles, note, list);
        root.setPadding(new Insets(8));
        root.getStyleClass().add("content");
    }

    public Parent getRoot() {
        return root;
    }

    public void refresh() {
        refreshProjectFilter();
        reloadList();
    }

    private void reloadList() {
        List<Task> scoped = tasksForSelectedProject();
        list.getItems().clear();
        if (byDependency.isSelected()) {
            showDependencyOrder(scoped);
            return;
        }
        PrioritisationStrategy strategy = byPriority.isSelected()
                ? new HighestPriorityStrategy()
                : new EarliestDueDateStrategy();
        List<Task> ranked = workspace.taskService.getNextTasks(scoped, strategy);
        note.setText(scopeNote() + "Completed tasks are hidden. " + ranked.size() + " open task(s).");
        fill(ranked);
    }

    private void refreshProjectFilter() {
        updatingFilter = true;
        try {
            String previous = projectFilter.getValue();
            projectFilter.getItems().clear();
            projectFilter.getItems().add("All projects");
            for (Project project : workspace.projects) {
                projectFilter.getItems().add(project.getName());
            }
            if (previous != null && projectFilter.getItems().contains(previous)) {
                projectFilter.setValue(previous);
            } else {
                projectFilter.setValue("All projects");
            }
        } finally {
            updatingFilter = false;
        }
    }

    private List<Task> tasksForSelectedProject() {
        String selected = projectFilter.getValue();
        if (selected == null || "All projects".equals(selected)) {
            return workspace.eprms.allTasks();
        }
        for (Project project : workspace.eprms.getProjects()) {
            if (project.getName().equals(selected)) {
                return List.copyOf(project.getTasks());
            }
        }
        return List.of();
    }

    private String scopeNote() {
        String selected = projectFilter.getValue();
        if (selected == null || "All projects".equals(selected)) {
            return "";
        }
        return "Showing " + selected + ". ";
    }

    private void showDependencyOrder(List<Task> all) {
        List<Task> open = new ArrayList<>();
        for (Task task : all) {
            if (task.getStatus() != TaskStatus.DONE) {
                open.add(task);
            }
        }
        try {
            List<Task> ordered = workspace.dependencies.workingOrder(open);
            note.setText(scopeNote()
                    + "Working order respects dependencies. Time complexity is O(V + E).");
            fill(ordered);
        } catch (CircularDependencyException ex) {
            note.setText(ex.getMessage());
            list.getItems().add(Line.message("Fix the dependency loop before a working order can be shown."));
        }
    }

    private void fill(List<Task> tasks) {
        if (tasks.isEmpty()) {
            list.getItems().add(Line.message("Nothing to do. Every task is done, or there are no tasks yet."));
            return;
        }
        int rank = 1;
        for (Task task : tasks) {
            StringBuilder line = new StringBuilder();
            line.append(rank).append(".  ").append(task.getTitle())
                    .append("   ·   ").append(projectName(task))
                    .append("   ·   ").append(Labels.status(task.getStatus()))
                    .append("   ·   due ").append(task.getDueDate())
                    .append("   ·   priority ").append(task.getPriority());
            String blockers = blockerSummary(task);
            if (!blockers.isEmpty()) {
                line.append("   ·   waiting on: ").append(blockers);
            }
            boolean overdue = task.isOverdue();
            if (overdue) {
                line.append("   ·   OVERDUE");
            }
            list.getItems().add(new Line(line.toString(), overdue));
            rank++;
        }
    }

    private String projectName(Task task) {
        Project project = findProject(task);
        return project == null ? "Unknown project" : project.getName();
    }

    private String blockerSummary(Task task) {
        Project project = findProject(task);
        if (project == null || task.getDependsOn().isEmpty()) {
            return "";
        }
        List<String> waiting = new ArrayList<>();
        for (var id : task.getDependsOn()) {
            Task other = project.findTask(id);
            if (other != null && other.getStatus() != TaskStatus.DONE) {
                waiting.add(other.getTitle());
            }
        }
        return String.join(", ", waiting);
    }

    private Project findProject(Task task) {
        for (Project project : workspace.projects) {
            if (project.findTask(task.getId()) != null) {
                return project;
            }
        }
        return null;
    }

    private static final class Line {
        private final String text;
        private final boolean overdue;

        private Line(String text, boolean overdue) {
            this.text = text;
            this.overdue = overdue;
        }

        private static Line message(String text) {
            return new Line(text, false);
        }
    }
}
