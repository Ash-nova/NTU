package uk.ac.ntu.eprms.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Parent;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.beans.property.SimpleStringProperty;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.Task;
import uk.ac.ntu.eprms.domain.TaskStatus;
import uk.ac.ntu.eprms.domain.TeamMember;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Charts and counts produced by {@link uk.ac.ntu.eprms.service.StatisticsService}.
 */
public final class StatisticsController {

    private static final DateTimeFormatter DATES = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final Workspace workspace;
    private final ComboBox<String> projectFilter = new ComboBox<>();
    private final Label overallInsight = new Label();
    private final Label activeInsight = new Label();
    private final Label topProjectInsight = new Label();
    private final Label blockedInsight = new Label();
    private final Label statTotal = new Label();
    private final Label statDone = new Label();
    private final Label statProgress = new Label();
    private final Label statTodo = new Label();
    private final Label statOverdue = new Label();
    private final VBox projectBars = new VBox(10);
    private final PieChart statusChart = new PieChart();
    private final Label statusEmpty = new Label("No tasks to chart yet.");
    private final StackPane chartPane = new StackPane();
    private final VBox teamBars = new VBox(10);
    private final TableView<OverdueRow> overdueTable = new TableView<>();
    private final VBox content = new VBox(14);
    private final ScrollPane root = new ScrollPane(content);
    private boolean updatingFilter;

    public StatisticsController(Workspace workspace) {
        this.workspace = workspace;
        buildShell();
    }

    public Parent getRoot() {
        return root;
    }

    public void refresh() {
        refreshProjectFilter();
        rebuild();
    }

    private void buildShell() {
        content.setPadding(new Insets(4));
        content.getStyleClass().add("content");
        root.setFitToWidth(true);
        root.setFitToHeight(true);
        root.getStyleClass().add("stats-scroll");

        Label heading = new Label("Statistics & Reports");
        heading.getStyleClass().add("section-title");
        Label subtitle = new Label("Live overview of completion, workload and overdue work.");
        subtitle.getStyleClass().add("hint");
        VBox titleBlock = new VBox(2, heading, subtitle);

        Button refreshButton = new Button("Refresh");
        refreshButton.setOnAction(event -> refresh());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, titleBlock, spacer, refreshButton);
        header.setAlignment(Pos.CENTER_LEFT);

        projectFilter.setPrefWidth(200);
        projectFilter.setOnAction(event -> {
            if (!updatingFilter) {
                rebuild();
            }
        });
        Label filterLabel = new Label("Project");
        HBox filterRow = new HBox(10, filterLabel, projectFilter);
        filterRow.setAlignment(Pos.CENTER_LEFT);
        filterRow.getStyleClass().add("toolbar");

        HBox summary = new HBox(10,
                metricBox("Total tasks", statTotal, "metric-total"),
                metricBox("Completed", statDone, "metric-done"),
                metricBox("In progress", statProgress, "metric-progress"),
                metricBox("To do", statTodo, "metric-muted"),
                metricBox("Overdue", statOverdue, "metric-overdue"));
        summary.getStyleClass().add("overview-stats");

        HBox insights = new HBox(10,
                insightCard("Overall completion", overallInsight),
                insightCard("Most open workload", activeInsight),
                insightCard("Highest completion", topProjectInsight),
                insightCard("Blocked tasks", blockedInsight));
        insights.getStyleClass().add("overview-stats");

        Label projectsHeading = new Label("Project completion");
        projectsHeading.getStyleClass().add("subsection-title");
        projectBars.getStyleClass().add("stats-section-card");

        Label statusHeading = new Label("Tasks by status");
        statusHeading.getStyleClass().add("subsection-title");
        statusChart.setLabelsVisible(true);
        statusChart.setLegendSide(Side.RIGHT);
        statusChart.setLegendVisible(true);
        statusChart.setPrefSize(320, 220);
        statusChart.setMinSize(280, 180);
        statusChart.setMaxHeight(240);
        statusChart.getStyleClass().add("status-pie");
        statusEmpty.getStyleClass().add("hint");
        chartPane.getChildren().addAll(statusChart, statusEmpty);
        chartPane.getStyleClass().add("stats-section-card");

        Label overdueHeading = new Label("Overdue tasks");
        overdueHeading.getStyleClass().add("subsection-title");
        configureOverdueTable();

        Label teamHeading = new Label("Team workload");
        teamHeading.getStyleClass().add("subsection-title");
        teamBars.getStyleClass().add("stats-section-card");

        VBox projectsSection = new VBox(8, projectsHeading, projectBars);
        VBox statusSection = new VBox(8, statusHeading, chartPane);
        HBox mid = new HBox(14, projectsSection, statusSection);
        HBox.setHgrow(projectsSection, Priority.ALWAYS);
        HBox.setHgrow(statusSection, Priority.ALWAYS);
        projectsSection.setMinWidth(280);
        statusSection.setMinWidth(280);

        VBox overdueSection = new VBox(8, overdueHeading, overdueTable);
        VBox teamSection = new VBox(8, teamHeading, teamBars);

        content.getChildren().setAll(header, filterRow, summary, insights, mid,
                overdueSection, teamSection);
    }

    private static VBox metricBox(String caption, Label value, String style) {
        Label captionLabel = new Label(caption);
        captionLabel.getStyleClass().add("metric-caption");
        value.getStyleClass().add("metric-value");
        VBox box = new VBox(2, captionLabel, value);
        box.getStyleClass().addAll("metric-box", style);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static VBox insightCard(String caption, Label value) {
        Label captionLabel = new Label(caption);
        captionLabel.getStyleClass().add("metric-caption");
        value.getStyleClass().add("insight-value");
        value.setWrapText(true);
        VBox box = new VBox(4, captionLabel, value);
        box.getStyleClass().addAll("metric-box", "insight-card");
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private void configureOverdueTable() {
        TableColumn<OverdueRow, String> title = new TableColumn<>("Task");
        title.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().task.getTitle()));
        TableColumn<OverdueRow, String> project = new TableColumn<>("Project");
        project.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().project.getName()));
        TableColumn<OverdueRow, String> assignee = new TableColumn<>("Assignee");
        assignee.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().assignee));
        TableColumn<OverdueRow, String> due = new TableColumn<>("Due");
        due.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().task.getDueDate() == null
                        ? "" : DATES.format(data.getValue().task.getDueDate())));

        overdueTable.getColumns().setAll(title, project, assignee, due);
        overdueTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        overdueTable.setFixedCellSize(36);
        overdueTable.setMinHeight(160);
        overdueTable.setPrefHeight(200);
        overdueTable.setPlaceholder(new Label("No overdue tasks. Double-click a row to open its project."));
        overdueTable.setRowFactory(view -> {
            TableRow<OverdueRow> row = new TableRow<>() {
                @Override
                protected void updateItem(OverdueRow item, boolean empty) {
                    super.updateItem(item, empty);
                    getStyleClass().remove("overdue-row");
                    if (item != null && !empty) {
                        getStyleClass().add("overdue-row");
                    }
                }
            };
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && row.getItem() != null) {
                    workspace.openProjectRequest.set(row.getItem().project.getId());
                }
            });
            return row;
        });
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

    private void rebuild() {
        List<Project> scopedProjects = scopedProjects();
        List<Task> tasks = scopedTasks(scopedProjects);

        long done = tasks.stream().filter(task -> task.getStatus() == TaskStatus.DONE).count();
        long inProgress = tasks.stream().filter(task -> task.getStatus() == TaskStatus.IN_PROGRESS).count();
        long todo = tasks.stream().filter(task -> task.getStatus() == TaskStatus.TO_DO).count();
        List<Task> overdue = new ArrayList<>(workspace.statistics.overdueTasks(tasks));
        overdue.sort(Comparator.comparing(Task::getDueDate,
                Comparator.nullsLast(Comparator.naturalOrder())));

        statTotal.setText(Integer.toString(tasks.size()));
        statDone.setText(Long.toString(done));
        statProgress.setText(Long.toString(inProgress));
        statTodo.setText(Long.toString(todo));
        statOverdue.setText(Integer.toString(overdue.size()));

        double overall = tasks.isEmpty() ? 0 : (done * 100.0) / tasks.size();
        overallInsight.setText(Math.round(overall) + "%");
        activeInsight.setText(mostActiveName(tasks));
        topProjectInsight.setText(highestCompletionName(scopedProjects));
        blockedInsight.setText(Integer.toString(countBlocked(scopedProjects)));

        rebuildProjectBars(scopedProjects);
        rebuildStatusChart(tasks);
        rebuildOverdueTable(overdue);
        rebuildTeamBars(tasks);
    }

    private List<Project> scopedProjects() {
        String selected = projectFilter.getValue();
        if (selected == null || "All projects".equals(selected)) {
            return List.copyOf(workspace.eprms.getProjects());
        }
        return workspace.eprms.getProjects().stream()
                .filter(project -> project.getName().equals(selected))
                .toList();
    }

    private static List<Task> scopedTasks(List<Project> projects) {
        List<Task> tasks = new ArrayList<>();
        for (Project project : projects) {
            tasks.addAll(project.getTasks());
        }
        return tasks;
    }

    private void rebuildProjectBars(List<Project> projects) {
        projectBars.getChildren().clear();
        if (projects.isEmpty()) {
            Label empty = new Label("Add a project to see completion.");
            empty.getStyleClass().add("hint");
            projectBars.getChildren().add(empty);
            return;
        }
        for (Project project : projects) {
            int total = project.getTasks().size();
            long done = project.getTasks().stream()
                    .filter(task -> task.getStatus() == TaskStatus.DONE)
                    .count();
            double percent = workspace.statistics.completionPercentage(project);
            Label name = new Label(project.getName());
            name.getStyleClass().add("stats-project-name");
            Label detail = new Label(total == 0
                    ? "No tasks yet"
                    : Math.round(percent) + "%  ·  " + done + "/" + total + " done");
            detail.getStyleClass().add("hint");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(8, name, spacer, detail);
            row.setAlignment(Pos.CENTER_LEFT);

            ProgressBar bar = new ProgressBar(percent / 100.0);
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.getStyleClass().add("project-progress");
            bar.getStyleClass().add(progressTone(percent, total));
            projectBars.getChildren().add(new VBox(4, row, bar));
        }
    }

    private void rebuildStatusChart(List<Task> tasks) {
        statusChart.getData().clear();
        Map<TaskStatus, Long> counts = workspace.statistics.countByStatus(tasks);
        boolean empty = tasks.isEmpty();
        statusChart.setVisible(!empty);
        statusChart.setManaged(!empty);
        statusEmpty.setVisible(empty);
        statusEmpty.setManaged(empty);
        if (empty) {
            return;
        }
        long total = tasks.size();
        addSlice(statusChart, "To do", counts.get(TaskStatus.TO_DO), total);
        addSlice(statusChart, "In progress", counts.get(TaskStatus.IN_PROGRESS), total);
        addSlice(statusChart, "Done", counts.get(TaskStatus.DONE), total);
        statusChart.setTitle(null);
    }

    private static void addSlice(PieChart chart, String name, long count, long total) {
        if (count <= 0) {
            return;
        }
        long percent = Math.round((count * 100.0) / total);
        chart.getData().add(new PieChart.Data(name + " · " + count + " (" + percent + "%)", count));
    }

    private void rebuildOverdueTable(List<Task> overdue) {
        List<OverdueRow> rows = new ArrayList<>();
        for (Task task : overdue) {
            Project project = findProject(task);
            if (project == null) {
                continue;
            }
            rows.add(new OverdueRow(project, task, assigneeName(task)));
        }
        overdueTable.getItems().setAll(rows);
        double needed = 56 + Math.max(1, rows.size()) * 36.0;
        overdueTable.setPrefHeight(Math.max(160, Math.min(280, needed)));
    }

    private void rebuildTeamBars(List<Task> tasks) {
        teamBars.getChildren().clear();
        if (workspace.members.isEmpty()) {
            Label none = new Label("No team members yet.");
            none.getStyleClass().add("hint");
            teamBars.getChildren().add(none);
            return;
        }
        int max = 1;
        for (TeamMember member : workspace.members) {
            max = Math.max(max, countForMember(tasks, member.getId()));
        }
        for (TeamMember member : workspace.members) {
            long done = tasks.stream()
                    .filter(task -> member.getId().equals(task.getAssigneeId()))
                    .filter(task -> task.getStatus() == TaskStatus.DONE)
                    .count();
            long progress = tasks.stream()
                    .filter(task -> member.getId().equals(task.getAssigneeId()))
                    .filter(task -> task.getStatus() == TaskStatus.IN_PROGRESS)
                    .count();
            long todo = tasks.stream()
                    .filter(task -> member.getId().equals(task.getAssigneeId()))
                    .filter(task -> task.getStatus() == TaskStatus.TO_DO)
                    .count();
            long total = done + progress + todo;

            Label name = new Label(member.getName());
            name.getStyleClass().add("stats-project-name");
            Label detail = new Label(total == 0
                    ? "No assigned tasks"
                    : done + " done · " + progress + " in progress · " + todo + " to do");
            detail.getStyleClass().add("hint");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox header = new HBox(8, name, spacer, detail);
            header.setAlignment(Pos.CENTER_LEFT);

            HBox stack = new HBox(2);
            stack.getStyleClass().add("workload-stack");
            if (total == 0) {
                Region empty = new Region();
                empty.getStyleClass().add("workload-empty");
                empty.setPrefHeight(12);
                HBox.setHgrow(empty, Priority.ALWAYS);
                stack.getChildren().add(empty);
            } else {
                addWorkloadSegment(stack, done, max, "workload-done");
                addWorkloadSegment(stack, progress, max, "workload-progress");
                addWorkloadSegment(stack, todo, max, "workload-todo");
                Region pad = new Region();
                HBox.setHgrow(pad, Priority.ALWAYS);
                stack.getChildren().add(pad);
            }
            teamBars.getChildren().add(new VBox(4, header, stack));
        }
    }

    private static void addWorkloadSegment(HBox stack, long count, int max, String style) {
        if (count <= 0) {
            return;
        }
        Region segment = new Region();
        segment.getStyleClass().addAll("workload-segment", style);
        segment.setPrefHeight(12);
        segment.setMinHeight(12);
        segment.setPrefWidth(Math.max(8, (count * 220.0) / max));
        stack.getChildren().add(segment);
    }

    private static int countForMember(List<Task> tasks, UUID memberId) {
        int count = 0;
        for (Task task : tasks) {
            if (memberId.equals(task.getAssigneeId())) {
                count++;
            }
        }
        return count;
    }

    private String mostActiveName(List<Task> tasks) {
        Map<UUID, Long> active = workspace.statistics.activeTasksByMember(tasks);
        TeamMember best = null;
        long bestCount = -1;
        for (TeamMember member : workspace.members) {
            long count = active.getOrDefault(member.getId(), 0L);
            if (count > bestCount) {
                bestCount = count;
                best = member;
            }
        }
        if (best == null || bestCount <= 0) {
            return "—";
        }
        return best.getName() + " (" + bestCount
                + (bestCount == 1 ? " open task)" : " open tasks)");
    }

    private String highestCompletionName(List<Project> projects) {
        Project best = null;
        double bestPercent = -1;
        for (Project project : projects) {
            if (project.getTasks().isEmpty()) {
                continue;
            }
            double percent = workspace.statistics.completionPercentage(project);
            if (percent > bestPercent) {
                bestPercent = percent;
                best = project;
            }
        }
        if (best == null) {
            return "—";
        }
        return best.getName() + " (" + Math.round(bestPercent) + "%)";
    }

    private int countBlocked(List<Project> projects) {
        int blocked = 0;
        for (Project project : projects) {
            for (Task task : project.getTasks()) {
                if (task.getStatus() == TaskStatus.DONE) {
                    continue;
                }
                for (UUID id : task.getDependsOn()) {
                    Task other = project.findTask(id);
                    if (other != null && other.getStatus() != TaskStatus.DONE) {
                        blocked++;
                        break;
                    }
                }
            }
        }
        return blocked;
    }

    private static String progressTone(double percent, int total) {
        if (total == 0) {
            return "progress-empty";
        }
        if (percent >= 100) {
            return "progress-complete";
        }
        if (percent >= 60) {
            return "progress-good";
        }
        if (percent >= 30) {
            return "progress-mid";
        }
        return "progress-low";
    }

    private Project findProject(Task task) {
        for (Project project : workspace.projects) {
            if (project.findTask(task.getId()) != null) {
                return project;
            }
        }
        return null;
    }

    private String assigneeName(Task task) {
        TeamMember member = workspace.eprms.findMember(task.getAssigneeId());
        return member == null ? "Unassigned" : member.getName();
    }

    private static final class OverdueRow {
        private final Project project;
        private final Task task;
        private final String assignee;

        private OverdueRow(Project project, Task task, String assignee) {
            this.project = project;
            this.task = task;
            this.assignee = assignee;
        }
    }
}
