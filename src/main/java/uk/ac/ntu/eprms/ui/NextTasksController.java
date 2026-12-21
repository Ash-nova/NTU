package uk.ac.ntu.eprms.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.Task;
import uk.ac.ntu.eprms.domain.TaskStatus;
import uk.ac.ntu.eprms.domain.TeamMember;
import uk.ac.ntu.eprms.service.CircularDependencyException;
import uk.ac.ntu.eprms.service.EarliestDueDateStrategy;
import uk.ac.ntu.eprms.service.HighestPriorityStrategy;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Ranked open-task workspace with summary cards, structured rows and quick actions.
 */
public final class NextTasksController {

    private static final DateTimeFormatter DATES = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final Workspace workspace;
    private final TableView<Row> table = new TableView<>();
    private final Label openCount = new Label();
    private final Label note = new Label();
    private final Label statOverdue = new Label();
    private final Label statToday = new Label();
    private final Label statUpcoming = new Label();
    private final Label statBlocked = new Label();
    private final ComboBox<String> projectFilter = new ComboBox<>();
    private final ComboBox<String> sortChoice = new ComboBox<>();
    private final Label detailTitle = new Label();
    private final Label detailMeta = new Label();
    private final Label detailDependency = new Label();
    private final ListView<Task> blockerList = new ListView<>();
    private final VBox detailPanel = new VBox(8);
    private final BorderPane root = new BorderPane();
    /** True while rebuilding the project combo so setValue does not re-enter refresh. */
    private boolean updatingFilter;

    public NextTasksController(Workspace workspace) {
        this.workspace = workspace;
        build();
    }

    public Parent getRoot() {
        return root;
    }

    public void refresh() {
        refreshProjectFilter();
        reloadTable();
    }

    private void build() {
        Label heading = new Label("Next Tasks");
        heading.getStyleClass().add("section-title");
        Label subtitle = new Label("Your upcoming tasks and priorities across projects.");
        subtitle.getStyleClass().add("hint");
        VBox titleBlock = new VBox(2, heading, subtitle);

        openCount.getStyleClass().add("count-badge");
        Button refresh = new Button("Refresh");
        refresh.setOnAction(event -> refresh());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, titleBlock, spacer, openCount, refresh);
        header.setAlignment(Pos.CENTER_LEFT);

        HBox stats = new HBox(10,
                metricBox("Overdue", statOverdue, "metric-overdue"),
                metricBox("Due today", statToday, "metric-progress"),
                metricBox("Upcoming", statUpcoming, "metric-total"),
                metricBox("Blocked", statBlocked, "metric-muted"));
        stats.getStyleClass().add("overview-stats");

        projectFilter.setPrefWidth(180);
        projectFilter.setOnAction(event -> {
            if (!updatingFilter) {
                reloadTable();
            }
        });
        sortChoice.getItems().addAll(
                "Due date (earliest first)",
                "Priority (highest first)",
                "Dependency order");
        sortChoice.setValue("Due date (earliest first)");
        sortChoice.setPrefWidth(200);
        sortChoice.setOnAction(event -> {
            if (!updatingFilter) {
                reloadTable();
            }
        });
        Label projectLabel = new Label("Project");
        Label sortLabel = new Label("Sort");
        HBox filters = new HBox(12, projectLabel, projectFilter, sortLabel, sortChoice);
        filters.setAlignment(Pos.CENTER_LEFT);
        filters.getStyleClass().add("toolbar");

        configureTable();
        note.getStyleClass().add("hint");
        buildDetailPanel();

        VBox top = new VBox(10, header, stats, filters);
        root.setTop(top);
        root.setCenter(table);
        root.setRight(detailPanel);
        root.setBottom(note);
        root.getStyleClass().add("content");
        BorderPane.setMargin(top, new Insets(0, 0, 10, 0));
        BorderPane.setMargin(detailPanel, new Insets(0, 0, 0, 12));
        BorderPane.setMargin(note, new Insets(8, 0, 0, 0));
        showDetail(null);
    }

    private void buildDetailPanel() {
        detailTitle.getStyleClass().add("subsection-title");
        detailMeta.getStyleClass().add("hint");
        detailMeta.setWrapText(true);
        detailDependency.getStyleClass().add("hint");
        detailDependency.setWrapText(true);
        Label blockersHeading = new Label("Waiting on");
        blockersHeading.getStyleClass().add("hint");
        blockerList.setPrefHeight(160);
        blockerList.setPlaceholder(new Label("No incomplete dependencies."));
        blockerList.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(Task task, boolean empty) {
                super.updateItem(task, empty);
                if (empty || task == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label title = new Label(task.getTitle());
                title.setWrapText(true);
                Label status = new Label(Labels.status(task.getStatus()));
                status.getStyleClass().add(switch (task.getStatus()) {
                    case TO_DO -> "status-todo";
                    case IN_PROGRESS -> "status-progress";
                    case DONE -> "status-done";
                });
                VBox box = new VBox(4, title, status);
                setGraphic(box);
                setText(null);
            }
        });
        blockerList.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                Task blocker = blockerList.getSelectionModel().getSelectedItem();
                Project project = findProject(blocker);
                if (project != null) {
                    workspace.openProjectRequest.set(project.getId());
                }
            }
        });

        Button openProject = new Button("Open project");
        openProject.setMaxWidth(Double.MAX_VALUE);
        openProject.setOnAction(event -> {
            Row row = table.getSelectionModel().getSelectedItem();
            if (row != null) {
                workspace.openProjectRequest.set(row.project.getId());
            }
        });

        detailPanel.getChildren().setAll(detailTitle, detailMeta, detailDependency,
                blockersHeading, blockerList, openProject);
        detailPanel.getStyleClass().add("next-detail-panel");
        detailPanel.setPrefWidth(240);
        detailPanel.setMinWidth(220);
        detailPanel.setMaxWidth(280);
        VBox.setVgrow(blockerList, Priority.ALWAYS);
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
        table.setFixedCellSize(40);
        table.setMinHeight(220);
        table.getColumns().add(priorityColumn());
        table.getColumns().add(textColumn("Task", row -> row.task.getTitle()));
        table.getColumns().add(textColumn("Project", row -> row.project.getName()));
        table.getColumns().add(dueColumn());
        table.getColumns().add(statusColumn());
        table.getColumns().add(dependencyColumn());
        table.getColumns().add(assigneeColumn());
        table.getColumns().add(actionsColumn());
        ContextMenu menu = buildContextMenu();
        table.setRowFactory(view -> {
            TableRow<Row> row = new TableRow<>() {
                @Override
                protected void updateItem(Row item, boolean emptyRow) {
                    super.updateItem(item, emptyRow);
                    getStyleClass().removeAll("overdue-row", "blocked-row");
                    if (item != null && !emptyRow) {
                        if (item.task.isOverdue()) {
                            getStyleClass().add("overdue-row");
                        } else if (item.blocked) {
                            getStyleClass().add("blocked-row");
                        }
                    }
                }
            };
            row.setOnContextMenuRequested(event -> {
                if (!row.isEmpty() && row.getItem() != null) {
                    table.getSelectionModel().select(row.getItem());
                }
            });
            row.contextMenuProperty().bind(
                    javafx.beans.binding.Bindings.when(row.emptyProperty())
                            .then((ContextMenu) null)
                            .otherwise(menu));
            return row;
        });
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, value) -> showDetail(value));
        table.setPlaceholder(new Label("No open tasks for this filter."));
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    private ContextMenu buildContextMenu() {
        ContextMenu menu = new ContextMenu();
        MenuItem open = new MenuItem("Open project");
        MenuItem inProgress = new MenuItem("Mark as In progress");
        MenuItem done = new MenuItem("Mark as Completed");
        MenuItem assignee = new MenuItem("Change assignee");
        open.setOnAction(event -> {
            Row row = table.getSelectionModel().getSelectedItem();
            if (row != null) {
                workspace.openProjectRequest.set(row.project.getId());
            }
        });
        inProgress.setOnAction(event -> setStatus(TaskStatus.IN_PROGRESS));
        done.setOnAction(event -> setStatus(TaskStatus.DONE));
        assignee.setOnAction(event -> changeAssignee());
        menu.getItems().addAll(open, new SeparatorMenuItem(), inProgress, done, assignee);
        return menu;
    }

    private TableColumn<Row, String> textColumn(String title, java.util.function.Function<Row, String> value) {
        TableColumn<Row, String> column = new TableColumn<>(title);
        column.setCellValueFactory(data -> new SimpleStringProperty(value.apply(data.getValue())));
        return column;
    }

    private TableColumn<Row, String> priorityColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Priority");
        column.setCellValueFactory(data -> new SimpleStringProperty("P" + data.getValue().task.getPriority()));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label chip = new Label(item);
                int priority = getTableRow().getItem().task.getPriority();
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
        column.setCellValueFactory(data -> new SimpleStringProperty(dueLabel(data.getValue().task)));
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
                chip.getStyleClass().add(dueTone(task));
                setGraphic(chip);
                setText(null);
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

    private TableColumn<Row, String> dependencyColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Dependency");
        column.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().blocked ? "Blocked" : "Ready"));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Row row = getTableRow().getItem();
                Label chip = new Label(item);
                chip.getStyleClass().add(row.blocked ? "dep-blocked" : "dep-ready");
                if (row.blocked) {
                    chip.setTooltip(new Tooltip("Waiting for " + row.blockers.size()
                            + (row.blockers.size() == 1 ? " task" : " tasks")));
                }
                setGraphic(chip);
                setText(null);
            }
        });
        column.setMaxWidth(110);
        column.setMinWidth(90);
        return column;
    }

    private TableColumn<Row, String> assigneeColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Assignee");
        column.setCellValueFactory(data -> new SimpleStringProperty(assigneeName(data.getValue().task)));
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
                Label name = new Label(item);
                HBox box = new HBox(8, avatar, name);
                box.setAlignment(Pos.CENTER_LEFT);
                setGraphic(box);
                setText(null);
            }
        });
        return column;
    }

    private TableColumn<Row, String> actionsColumn() {
        TableColumn<Row, String> column = new TableColumn<>("Actions");
        column.setCellValueFactory(data -> new SimpleStringProperty(""));
        column.setCellFactory(col -> new TableCell<>() {
            private final MenuButton menu = new MenuButton("⋯");

            {
                menu.getStyleClass().add("icon-menu-button");
                MenuItem open = new MenuItem("Open project");
                MenuItem inProgress = new MenuItem("Mark as In progress");
                MenuItem done = new MenuItem("Mark as Completed");
                MenuItem assignee = new MenuItem("Change assignee");
                open.setOnAction(event -> {
                    Row row = currentRow();
                    if (row != null) {
                        workspace.openProjectRequest.set(row.project.getId());
                    }
                });
                inProgress.setOnAction(event -> {
                    selectCurrent();
                    setStatus(TaskStatus.IN_PROGRESS);
                });
                done.setOnAction(event -> {
                    selectCurrent();
                    setStatus(TaskStatus.DONE);
                });
                assignee.setOnAction(event -> {
                    selectCurrent();
                    changeAssignee();
                });
                menu.getItems().addAll(open, new SeparatorMenuItem(), inProgress, done, assignee);
            }

            private Row currentRow() {
                return getTableRow() == null ? null : getTableRow().getItem();
            }

            private void selectCurrent() {
                Row row = currentRow();
                if (row != null) {
                    table.getSelectionModel().select(row);
                }
            }

            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || currentRow() == null) {
                    setGraphic(null);
                    return;
                }
                setGraphic(menu);
                setText(null);
            }
        });
        column.setMaxWidth(90);
        column.setMinWidth(70);
        return column;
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

    private void reloadTable() {
        List<Task> scoped = tasksForSelectedProject();
        List<Task> open = openTasks(scoped);
        refreshSummary(open);
        openCount.setText(open.size() + (open.size() == 1 ? " open task" : " open tasks"));

        List<Row> rows = new ArrayList<>();
        String sort = sortChoice.getValue();
        try {
            List<Task> ordered;
            if ("Dependency order".equals(sort)) {
                ordered = workspace.dependencies.workingOrder(open);
                note.setText(scopeNote()
                        + "Working order respects dependencies. Double-click a blocker to open its project.");
            } else if ("Priority (highest first)".equals(sort)) {
                ordered = workspace.taskService.getNextTasks(scoped, new HighestPriorityStrategy());
                note.setText(scopeNote() + "Completed tasks are hidden. Right-click a row for quick actions.");
            } else {
                ordered = workspace.taskService.getNextTasks(scoped, new EarliestDueDateStrategy());
                note.setText(scopeNote() + "Completed tasks are hidden. Right-click a row for quick actions.");
            }
            for (Task task : ordered) {
                Project project = findProject(task);
                if (project == null) {
                    continue;
                }
                List<Task> blockers = incompleteBlockers(task, project);
                rows.add(new Row(project, task, blockers));
            }
        } catch (CircularDependencyException ex) {
            note.setText(ex.getMessage());
            table.getItems().clear();
            showDetail(null);
            return;
        }

        UUID selectedId = table.getSelectionModel().getSelectedItem() == null
                ? null : table.getSelectionModel().getSelectedItem().task.getId();
        table.getItems().setAll(rows);
        if (selectedId != null) {
            rows.stream()
                    .filter(row -> row.task.getId().equals(selectedId))
                    .findFirst()
                    .ifPresent(row -> table.getSelectionModel().select(row));
        }
        if (table.getSelectionModel().getSelectedItem() == null) {
            showDetail(null);
        }
    }

    private void refreshSummary(List<Task> open) {
        LocalDate today = LocalDate.now();
        long overdue = 0;
        long dueToday = 0;
        long upcoming = 0;
        long blocked = 0;
        for (Task task : open) {
            Project project = findProject(task);
            if (project != null && isBlocked(task, project)) {
                blocked++;
            }
            LocalDate due = task.getDueDate();
            if (due == null) {
                continue;
            }
            if (task.isOverdue()) {
                overdue++;
            } else if (due.equals(today)) {
                dueToday++;
            } else if (!due.isBefore(today) && !due.isAfter(today.plusDays(7))) {
                upcoming++;
            }
        }
        statOverdue.setText(Long.toString(overdue));
        statToday.setText(Long.toString(dueToday));
        statUpcoming.setText(Long.toString(upcoming));
        statBlocked.setText(Long.toString(blocked));
    }

    private void showDetail(Row row) {
        if (row == null) {
            detailPanel.setVisible(false);
            detailPanel.setManaged(false);
            return;
        }
        detailPanel.setVisible(true);
        detailPanel.setManaged(true);
        detailTitle.setText(row.task.getTitle());
        detailMeta.setText(row.project.getName()
                + "\nDue " + (row.task.getDueDate() == null ? "—" : DATES.format(row.task.getDueDate()))
                + "  ·  " + Labels.status(row.task.getStatus())
                + "  ·  P" + row.task.getPriority());
        if (row.blocked) {
            detailDependency.setText("Blocked — waiting for " + row.blockers.size()
                    + (row.blockers.size() == 1 ? " task." : " tasks."));
            detailDependency.getStyleClass().setAll("dep-blocked");
        } else if (row.task.getDependsOn().isEmpty()) {
            detailDependency.setText("Ready — no dependencies.");
            detailDependency.getStyleClass().setAll("dep-ready");
        } else {
            detailDependency.setText("Ready — all dependencies are done.");
            detailDependency.getStyleClass().setAll("dep-ready");
        }
        blockerList.getItems().setAll(row.blockers);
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

    private static List<Task> openTasks(List<Task> tasks) {
        List<Task> open = new ArrayList<>();
        for (Task task : tasks) {
            if (task.getStatus() != TaskStatus.DONE) {
                open.add(task);
            }
        }
        return open;
    }

    private String scopeNote() {
        String selected = projectFilter.getValue();
        if (selected == null || "All projects".equals(selected)) {
            return "";
        }
        return "Showing " + selected + ". ";
    }

    private List<Task> incompleteBlockers(Task task, Project project) {
        List<Task> waiting = new ArrayList<>();
        for (UUID id : task.getDependsOn()) {
            Task other = project.findTask(id);
            if (other != null && other.getStatus() != TaskStatus.DONE) {
                waiting.add(other);
            }
        }
        return waiting;
    }

    private boolean isBlocked(Task task, Project project) {
        return !incompleteBlockers(task, project).isEmpty();
    }

    private Project findProject(Task task) {
        if (task == null) {
            return null;
        }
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

    private static String dueLabel(Task task) {
        if (task.getDueDate() == null) {
            return "No date";
        }
        if (task.isOverdue()) {
            return "Overdue · " + DATES.format(task.getDueDate());
        }
        if (task.getDueDate().equals(LocalDate.now())) {
            return "Today · " + DATES.format(task.getDueDate());
        }
        if (!task.getDueDate().isAfter(LocalDate.now().plusDays(7))) {
            return "Upcoming · " + DATES.format(task.getDueDate());
        }
        return DATES.format(task.getDueDate());
    }

    private static String dueTone(Task task) {
        if (task.getDueDate() == null) {
            return "due-none";
        }
        if (task.isOverdue()) {
            return "due-overdue";
        }
        if (task.getDueDate().equals(LocalDate.now())) {
            return "due-today";
        }
        if (!task.getDueDate().isAfter(LocalDate.now().plusDays(7))) {
            return "due-upcoming";
        }
        return "due-later";
    }

    private void setStatus(TaskStatus status) {
        Row row = table.getSelectionModel().getSelectedItem();
        if (row == null) {
            return;
        }
        row.task.setStatus(status);
        workspace.eprms.updateTask(row.project.getId(), row.task);
        workspace.refreshFromService();
        workspace.saveInBackground();
        refresh();
    }

    private void changeAssignee() {
        Row row = table.getSelectionModel().getSelectedItem();
        if (row == null) {
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Change assignee");
        dialog.initOwner(root.getScene().getWindow());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        ComboBox<String> members = new ComboBox<>();
        members.getItems().add("Unassigned");
        for (TeamMember member : workspace.members) {
            members.getItems().add(member.getName());
        }
        members.setValue(assigneeName(row.task));
        VBox form = new VBox(8, Dialogs.fieldRow("Assignee", members));
        form.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(form);
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }

        UUID assigneeId = null;
        String selected = members.getValue();
        if (selected != null && !"Unassigned".equals(selected)) {
            for (TeamMember member : workspace.members) {
                if (member.getName().equals(selected)) {
                    assigneeId = member.getId();
                    break;
                }
            }
        }
        row.task.setAssigneeId(assigneeId);
        workspace.eprms.updateTask(row.project.getId(), row.task);
        workspace.refreshFromService();
        workspace.saveInBackground();
        refresh();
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
        private final List<Task> blockers;
        private final boolean blocked;

        private Row(Project project, Task task, List<Task> blockers) {
            this.project = project;
            this.task = task;
            this.blockers = List.copyOf(blockers);
            this.blocked = !blockers.isEmpty();
        }
    }
}
