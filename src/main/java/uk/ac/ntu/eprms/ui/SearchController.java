package uk.ac.ntu.eprms.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.Task;
import uk.ac.ntu.eprms.domain.TaskStatus;
import uk.ac.ntu.eprms.domain.TeamMember;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Cross-project search and filter screen. Uses the same {@link uk.ac.ntu.eprms.service.TaskService}
 * rules as the project task table, but looks across every project.
 */
public final class SearchController {

    private static final DateTimeFormatter DATES = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final Workspace workspace;
    private final TableView<Row> table = new TableView<>();
    private final TextField search = new TextField();
    private final ComboBox<String> projectFilter = new ComboBox<>();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private final ComboBox<String> priorityFilter = new ComboBox<>();
    private final ComboBox<String> memberFilter = new ComboBox<>();
    private final DatePicker fromDate = new DatePicker();
    private final DatePicker toDate = new DatePicker();
    private final Label summary = new Label();
    private final Label statTotal = new Label();
    private final Label statDone = new Label();
    private final Label statProgress = new Label();
    private final Label statOverdue = new Label();
    private final BorderPane root = new BorderPane();
    private int totalTaskCount;

    public SearchController(Workspace workspace) {
        this.workspace = workspace;
        build();
    }

    public Parent getRoot() {
        return root;
    }

    public void refresh() {
        refreshProjectFilter();
        refreshMemberFilter();
        applyFilters();
    }

    private void build() {
        Label heading = new Label("Search");
        heading.getStyleClass().add("section-title");
        Label subtitle = new Label("Find tasks across every project");
        subtitle.getStyleClass().add("hint");
        VBox titleBlock = new VBox(2, heading, subtitle);

        search.setPromptText("Search task titles across all projects");
        search.textProperty().addListener((obs, old, value) -> applyFilters());

        statusFilter.getItems().addAll("Any status", "To do", "In progress", "Done");
        statusFilter.setValue("Any status");
        statusFilter.setPrefWidth(120);
        statusFilter.setOnAction(event -> applyFilters());

        typeFilter.getItems().addAll("All types", "Feature", "Bug");
        typeFilter.setValue("All types");
        typeFilter.setPrefWidth(110);
        typeFilter.setOnAction(event -> applyFilters());

        priorityFilter.getItems().addAll("Any priority", "1", "2", "3", "4", "5");
        priorityFilter.setValue("Any priority");
        priorityFilter.setPrefWidth(120);
        priorityFilter.setOnAction(event -> applyFilters());

        projectFilter.setPrefWidth(150);
        projectFilter.setOnAction(event -> applyFilters());
        memberFilter.setPrefWidth(130);
        memberFilter.setOnAction(event -> applyFilters());
        fromDate.setPromptText("Due from");
        toDate.setPromptText("Due to");
        fromDate.setPrefWidth(130);
        toDate.setPrefWidth(130);
        fromDate.valueProperty().addListener((obs, old, value) -> applyFilters());
        toDate.valueProperty().addListener((obs, old, value) -> applyFilters());

        Button clear = new Button("Clear");
        clear.setOnAction(event -> clearFilters());

        search.setMinWidth(180);
        HBox.setHgrow(search, Priority.ALWAYS);
        FlowPane filters = new FlowPane(8, 8);
        filters.getStyleClass().add("filter-bar");
        filters.getChildren().addAll(search, clear, projectFilter, statusFilter, typeFilter,
                priorityFilter, memberFilter, fromDate, toDate);

        HBox stats = new HBox(10,
                metricBox("Total tasks", statTotal, "metric-total"),
                metricBox("Completed", statDone, "metric-done"),
                metricBox("In progress", statProgress, "metric-progress"),
                metricBox("Overdue", statOverdue, "metric-overdue"));
        stats.getStyleClass().add("overview-stats");

        configureTable();
        summary.getStyleClass().add("hint");

        VBox top = new VBox(10, titleBlock, filters, stats);
        root.setTop(top);
        root.setCenter(table);
        root.setBottom(summary);
        root.getStyleClass().add("content");
        BorderPane.setMargin(top, new Insets(0, 0, 10, 0));
        BorderPane.setMargin(summary, new Insets(8, 0, 0, 0));
        VBox.setVgrow(table, Priority.ALWAYS);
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

    private void configureTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setFixedCellSize(36);
        table.setMinHeight(220);
        table.getColumns().add(typeColumn());
        table.getColumns().add(textColumn("Title", row -> row.task.getTitle()));
        table.getColumns().add(textColumn("Project", row -> row.project.getName()));
        table.getColumns().add(priorityColumn());
        table.getColumns().add(dueColumn());
        table.getColumns().add(statusColumn());
        table.getColumns().add(assigneeColumn());
        table.setRowFactory(view -> new TableRow<>() {
            @Override
            protected void updateItem(Row row, boolean emptyRow) {
                super.updateItem(row, emptyRow);
                getStyleClass().remove("overdue-row");
                if (row != null && !emptyRow && row.task.isOverdue()) {
                    getStyleClass().add("overdue-row");
                }
            }
        });
        table.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                Row row = table.getSelectionModel().getSelectedItem();
                if (row != null) {
                    workspace.openProjectRequest.set(row.project.getId());
                }
            }
        });
        table.setPlaceholder(new Label("No tasks match the current search. Double-click a row to open its project."));
    }

    private TableColumn<Row, String> textColumn(String title, java.util.function.Function<Row, String> value) {
        TableColumn<Row, String> column = new TableColumn<>(title);
        column.setCellValueFactory(data -> new SimpleStringProperty(value.apply(data.getValue())));
        return column;
    }

    private TableColumn<Row, String> typeColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Type");
        column.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().task.getTypeName()));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label chip = new Label(item);
                chip.getStyleClass().add("Feature".equals(item) ? "type-feature" : "type-bug");
                setGraphic(chip);
                setText(null);
            }
        });
        column.setMaxWidth(100);
        column.setMinWidth(80);
        return column;
    }

    private TableColumn<Row, String> priorityColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Priority");
        column.setCellValueFactory(data -> new SimpleStringProperty(
                Integer.toString(data.getValue().task.getPriority())));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label chip = new Label(item);
                int priority = Integer.parseInt(item);
                if (priority >= 4) {
                    chip.getStyleClass().add("priority-high");
                } else if (priority == 3) {
                    chip.getStyleClass().add("priority-mid");
                } else {
                    chip.getStyleClass().add("priority-low");
                }
                setGraphic(chip);
                setText(null);
            }
        });
        column.setMaxWidth(90);
        column.setMinWidth(70);
        return column;
    }

    private TableColumn<Row, String> dueColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Due");
        column.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().task.getDueDate() == null
                        ? "" : DATES.format(data.getValue().task.getDueDate())));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Row row = getTableRow().getItem();
                if (item == null || item.isBlank()) {
                    setText("—");
                    setGraphic(null);
                    return;
                }
                if (row.task.isOverdue()) {
                    Label mark = new Label("!");
                    mark.getStyleClass().add("overdue-mark");
                    Label due = new Label(item);
                    due.getStyleClass().add("overdue-due");
                    HBox box = new HBox(6, mark, due);
                    box.setAlignment(Pos.CENTER_LEFT);
                    setGraphic(box);
                    setText(null);
                } else {
                    setText(item);
                    setGraphic(null);
                }
            }
        });
        return column;
    }

    private TableColumn<Row, String> statusColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Status");
        column.setCellValueFactory(data -> new SimpleStringProperty(Labels.status(data.getValue().task.getStatus())));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Task task = getTableRow().getItem().task;
                Label chip = new Label(item);
                chip.getStyleClass().add(switch (task.getStatus()) {
                    case TO_DO -> "status-todo";
                    case IN_PROGRESS -> "status-progress";
                    case DONE -> "status-done";
                });
                setGraphic(chip);
                setText(null);
            }
        });
        return column;
    }

    private TableColumn<Row, String> assigneeColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Assignee");
        column.setCellValueFactory(data -> new SimpleStringProperty(assigneeName(data.getValue())));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                if ("Unassigned".equals(item)) {
                    setText("Unassigned");
                    setGraphic(null);
                    return;
                }
                Label avatar = new Label(initials(item));
                avatar.getStyleClass().add("assignee-avatar");
                avatar.setTooltip(new Tooltip(item));
                Label name = new Label(item);
                HBox row = new HBox(8, avatar, name);
                row.setAlignment(Pos.CENTER_LEFT);
                setGraphic(row);
                setText(null);
            }
        });
        return column;
    }

    private void refreshProjectFilter() {
        String previous = projectFilter.getValue();
        projectFilter.getItems().clear();
        projectFilter.getItems().add("Any project");
        for (Project project : workspace.projects) {
            projectFilter.getItems().add(project.getName());
        }
        if (previous != null && projectFilter.getItems().contains(previous)) {
            projectFilter.setValue(previous);
        } else {
            projectFilter.setValue("Any project");
        }
    }

    private void refreshMemberFilter() {
        String previous = memberFilter.getValue();
        memberFilter.getItems().clear();
        memberFilter.getItems().add("Any member");
        memberFilter.getItems().add("Unassigned");
        for (TeamMember member : workspace.members) {
            memberFilter.getItems().add(member.getName());
        }
        if (previous != null && memberFilter.getItems().contains(previous)) {
            memberFilter.setValue(previous);
        } else {
            memberFilter.setValue("Any member");
        }
    }

    private void clearFilters() {
        search.clear();
        projectFilter.setValue("Any project");
        statusFilter.setValue("Any status");
        typeFilter.setValue("All types");
        priorityFilter.setValue("Any priority");
        memberFilter.setValue("Any member");
        fromDate.setValue(null);
        toDate.setValue(null);
        applyFilters();
    }

    private void applyFilters() {
        totalTaskCount = 0;
        List<Row> rows = new ArrayList<>();
        for (Project project : workspace.eprms.getProjects()) {
            totalTaskCount += project.getTasks().size();
            if (!matchesProject(project)) {
                continue;
            }
            List<Task> tasks = project.getTasks();
            tasks = workspace.taskService.searchByTitle(tasks, search.getText());
            tasks = workspace.taskService.filterByStatus(tasks, selectedStatus());
            tasks = filterByType(tasks);
            if (selectedPriority() != null) {
                tasks = workspace.taskService.filterByPriority(tasks, selectedPriority());
            }
            UUID memberId = selectedMemberId();
            if (memberId != null || "Unassigned".equals(memberFilter.getValue())) {
                tasks = workspace.taskService.filterByMember(tasks, memberId);
            }
            for (Task task : tasks) {
                if (inDueRange(task.getDueDate())) {
                    rows.add(new Row(project, task));
                }
            }
        }
        table.getItems().setAll(rows);
        refreshStats(rows);
        if (rows.isEmpty()) {
            summary.setText("No matching tasks. Double-click a result to open its project.");
        } else {
            summary.setText("Showing " + rows.size() + " of " + totalTaskCount
                    + " tasks. Overdue rows are highlighted. Double-click to open the project.");
        }
    }

    private void refreshStats(List<Row> rows) {
        long done = rows.stream().filter(row -> row.task.getStatus() == TaskStatus.DONE).count();
        long inProgress = rows.stream().filter(row -> row.task.getStatus() == TaskStatus.IN_PROGRESS).count();
        long overdue = rows.stream().filter(row -> row.task.isOverdue()).count();
        statTotal.setText(Integer.toString(rows.size()));
        statDone.setText(Long.toString(done));
        statProgress.setText(Long.toString(inProgress));
        statOverdue.setText(Long.toString(overdue));
    }

    private boolean matchesProject(Project project) {
        String selected = projectFilter.getValue();
        return selected == null || "Any project".equals(selected) || project.getName().equals(selected);
    }

    private List<Task> filterByType(List<Task> tasks) {
        String selected = typeFilter.getValue();
        if (selected == null || selected.startsWith("All")) {
            return tasks;
        }
        List<Task> matched = new ArrayList<>();
        for (Task task : tasks) {
            if (selected.equals(task.getTypeName())) {
                matched.add(task);
            }
        }
        return matched;
    }

    private boolean inDueRange(LocalDate due) {
        if (due == null) {
            return fromDate.getValue() == null && toDate.getValue() == null;
        }
        if (fromDate.getValue() != null && due.isBefore(fromDate.getValue())) {
            return false;
        }
        if (toDate.getValue() != null && due.isAfter(toDate.getValue())) {
            return false;
        }
        return true;
    }

    private TaskStatus selectedStatus() {
        return switch (statusFilter.getValue()) {
            case "To do" -> TaskStatus.TO_DO;
            case "In progress" -> TaskStatus.IN_PROGRESS;
            case "Done" -> TaskStatus.DONE;
            default -> null;
        };
    }

    private Integer selectedPriority() {
        String value = priorityFilter.getValue();
        if (value == null || value.startsWith("Any")) {
            return null;
        }
        return Integer.valueOf(value);
    }

    private UUID selectedMemberId() {
        String value = memberFilter.getValue();
        if (value == null || "Any member".equals(value) || "Unassigned".equals(value)) {
            return null;
        }
        for (TeamMember member : workspace.members) {
            if (member.getName().equals(value)) {
                return member.getId();
            }
        }
        return null;
    }

    private String assigneeName(Row row) {
        TeamMember member = workspace.eprms.findMember(row.task.getAssigneeId());
        return member == null ? "Unassigned" : member.getName();
    }

    private static String initials(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return "?";
        }
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    private static final class Row {
        private final Project project;
        private final Task task;

        private Row(Project project, Task task) {
            this.project = project;
            this.task = task;
        }
    }
}
