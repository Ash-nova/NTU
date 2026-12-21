package uk.ac.ntu.eprms.ui;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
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
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import uk.ac.ntu.eprms.domain.BugTask;
import uk.ac.ntu.eprms.domain.FeatureTask;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.Severity;
import uk.ac.ntu.eprms.domain.Task;
import uk.ac.ntu.eprms.domain.TaskStatus;
import uk.ac.ntu.eprms.domain.TeamMember;
import uk.ac.ntu.eprms.service.CircularDependencyException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Task table for the selected project, including search, filter, sort and the task dialog.
 */
public final class TaskDetailController {

    private static final DateTimeFormatter DATES = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final Workspace workspace;
    private final ObjectProperty<Project> current = new SimpleObjectProperty<>();
    private final TableView<Task> table = new TableView<>();
    private final TextField search = new TextField();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private final ComboBox<String> priorityFilter = new ComboBox<>();
    private final ComboBox<String> memberFilter = new ComboBox<>();
    private final ComboBox<String> sortChoice = new ComboBox<>();
    private final ComboBox<String> sortOrder = new ComboBox<>();
    private final Label empty = new Label("Select a project, or add a task to this one.");
    private final VBox overview = new VBox(8);
    private final Button panelToggle = new Button("<");
    private final Label overviewTitle = new Label();
    private final Label overviewStatus = new Label();
    private final Label overviewDescription = new Label();
    private final Label overviewMeta = new Label();
    private final Label statTotal = new Label();
    private final Label statDone = new Label();
    private final Label statProgress = new Label();
    private final Label statOverdue = new Label();
    private final Label completionLabel = new Label();
    private final ProgressBar completionBar = new ProgressBar(0);
    private final HBox statsRow = new HBox(10);
    private final BorderPane root = new BorderPane();
    private Runnable panelCollapseHandler = () -> { };

    public TaskDetailController(Workspace workspace) {
        this.workspace = workspace;
        build();
    }

    public Parent getRoot() {
        return root;
    }

    /**
     * Registers the action for collapsing or expanding the project list panel.
     *
     * @param handler called when the overview toggle is pressed
     */
    public void setPanelCollapseHandler(Runnable handler) {
        this.panelCollapseHandler = handler == null ? () -> { } : handler;
    }

    /**
     * Updates the toggle caption after the project list is shown or hidden.
     *
     * @param collapsed true when the project list is hidden
     */
    public void setPanelCollapsed(boolean collapsed) {
        panelToggle.setText(collapsed ? ">" : "<");
        panelToggle.setTooltip(new Tooltip(collapsed ? "Show projects" : "Hide projects"));
    }

    /**
     * Shows the tasks of one project. Pass null when nothing is selected.
     *
     * @param project selected project, or null
     */
    public void show(Project project) {
        current.set(project);
        refreshMemberFilter();
        refreshTable();
    }

    private void build() {
        search.setPromptText("Search title");
        search.textProperty().addListener((obs, old, value) -> refreshTable());

        statusFilter.getItems().addAll("All statuses", "To do", "In progress", "Done");
        statusFilter.setValue("All statuses");
        statusFilter.setPrefWidth(128);
        statusFilter.setMinWidth(120);
        statusFilter.setOnAction(event -> refreshTable());

        typeFilter.getItems().addAll("All types", "Feature", "Bug");
        typeFilter.setValue("All types");
        typeFilter.setPrefWidth(110);
        typeFilter.setMinWidth(100);
        typeFilter.setOnAction(event -> refreshTable());

        priorityFilter.getItems().addAll("All priorities", "1", "2", "3", "4", "5");
        priorityFilter.setValue("All priorities");
        priorityFilter.setPrefWidth(128);
        priorityFilter.setMinWidth(120);
        priorityFilter.setOnAction(event -> refreshTable());

        memberFilter.setPrefWidth(140);
        memberFilter.setMinWidth(120);
        memberFilter.setOnAction(event -> refreshTable());
        sortChoice.getItems().addAll("Due date", "Priority");
        sortChoice.setValue("Due date");
        sortChoice.setPrefWidth(110);
        sortChoice.setMinWidth(100);
        sortChoice.setOnAction(event -> refreshTable());
        sortOrder.getItems().addAll("Ascending", "Descending");
        sortOrder.setValue("Ascending");
        sortOrder.setPrefWidth(120);
        sortOrder.setMinWidth(110);
        sortOrder.setOnAction(event -> refreshTable());

        Button add = new Button("Add task");
        Button edit = new Button("Edit task");
        Button delete = new Button("Delete task");
        add.disableProperty().bind(current.isNull());
        edit.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        delete.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        add.setOnAction(event -> editTask(null));
        edit.setOnAction(event -> editTask(table.getSelectionModel().getSelectedItem()));
        delete.setOnAction(event -> deleteSelected());

        search.setMinWidth(140);
        search.setPrefWidth(180);
        FlowPane filters = new FlowPane(8, 8);
        filters.getStyleClass().add("filter-bar");
        filters.getChildren().addAll(search, statusFilter, typeFilter, priorityFilter,
                memberFilter, sortChoice, sortOrder, add, edit, delete);

        buildOverview();
        configureTable();
        empty.getStyleClass().add("hint");
        empty.setPadding(new Insets(4, 0, 0, 0));

        statsRow.getChildren().setAll(
                metricBox("Total tasks", statTotal, "metric-total"),
                metricBox("Completed", statDone, "metric-done"),
                metricBox("In progress", statProgress, "metric-progress"),
                metricBox("Overdue", statOverdue, "metric-overdue"));
        statsRow.getStyleClass().add("overview-stats");
        statsRow.setVisible(false);
        statsRow.setManaged(false);

        VBox top = new VBox(8, overview, filters);
        root.setTop(top);
        VBox center = new VBox(8, statsRow, table, empty);
        VBox.setVgrow(table, Priority.ALWAYS);
        root.setCenter(center);
        BorderPane.setMargin(top, new Insets(0, 0, 8, 0));
    }

    private void buildOverview() {
        panelToggle.getStyleClass().add("panel-toggle");
        panelToggle.setOnAction(event -> panelCollapseHandler.run());
        setPanelCollapsed(false);

        overviewTitle.getStyleClass().add("overview-title");
        overviewDescription.getStyleClass().add("overview-description");
        overviewDescription.setWrapText(true);
        overviewDescription.setMaxHeight(40);
        overviewMeta.getStyleClass().add("overview-meta");
        completionBar.setPrefWidth(160);
        completionBar.setMaxWidth(220);
        completionBar.setPrefHeight(10);
        completionBar.setMinHeight(10);
        completionBar.getStyleClass().add("overview-progress");
        completionLabel.getStyleClass().add("overview-meta");

        HBox titleRow = new HBox(10, overviewTitle, overviewStatus);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(10, panelToggle, titleRow, spacer);
        header.setAlignment(Pos.CENTER_LEFT);

        Region metaSpacer = new Region();
        HBox.setHgrow(metaSpacer, Priority.ALWAYS);
        HBox metaRow = new HBox(10, overviewMeta, metaSpacer, completionLabel, completionBar);
        metaRow.setAlignment(Pos.CENTER_LEFT);
        metaRow.getStyleClass().add("overview-meta-row");

        overview.getChildren().setAll(header, overviewDescription, metaRow);
        overview.getStyleClass().add("project-overview");
        overview.setVisible(false);
        overview.setManaged(false);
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

    private void refreshOverview(Project project) {
        if (project == null) {
            overview.setVisible(false);
            overview.setManaged(false);
            statsRow.setVisible(false);
            statsRow.setManaged(false);
            return;
        }
        overview.setVisible(true);
        overview.setManaged(true);
        statsRow.setVisible(true);
        statsRow.setManaged(true);
        overviewTitle.setText(project.getName());

        boolean active = ProjectListController.isActive(project);
        overviewStatus.setText(active ? "Active" : "Inactive");
        overviewStatus.getStyleClass().setAll(active ? "badge-active" : "badge-inactive");

        String description = project.getDescription();
        if (description == null || description.isBlank()) {
            overviewDescription.setText("No description for this project.");
            if (!overviewDescription.getStyleClass().contains("hint")) {
                overviewDescription.getStyleClass().add("hint");
            }
        } else {
            overviewDescription.setText(description);
            overviewDescription.getStyleClass().remove("hint");
        }

        List<Task> tasks = project.getTasks();
        overviewMeta.setText("Created: " + DATES.format(dummyCreatedDate(project))
                + "   ·   Total tasks: " + tasks.size());

        long done = tasks.stream().filter(task -> task.getStatus() == TaskStatus.DONE).count();
        long inProgress = tasks.stream().filter(task -> task.getStatus() == TaskStatus.IN_PROGRESS).count();
        long overdue = workspace.statistics.overdueTasks(tasks).size();
        double percent = workspace.statistics.completionPercentage(project);

        statTotal.setText(Integer.toString(tasks.size()));
        statDone.setText(Long.toString(done));
        statProgress.setText(Long.toString(inProgress));
        statOverdue.setText(Long.toString(overdue));
        completionLabel.setText(tasks.isEmpty() ? "Completion: —" : "Completion: " + Math.round(percent) + "%");
        completionBar.setProgress(tasks.isEmpty() ? 0 : percent / 100.0);
    }

    /**
     * Display-only created date: earliest task due date, else a stable date from the project id.
     */
    private static LocalDate dummyCreatedDate(Project project) {
        LocalDate earliest = null;
        for (Task task : project.getTasks()) {
            LocalDate due = task.getDueDate();
            if (due != null && (earliest == null || due.isBefore(earliest))) {
                earliest = due;
            }
        }
        if (earliest != null) {
            return earliest;
        }
        int dayOffset = Math.floorMod(project.getId().hashCode(), 60);
        return LocalDate.of(2026, 11, 1).plusDays(dayOffset);
    }

    private void configureTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.getColumns().add(titleColumn());
        table.getColumns().add(column("Type", Task::getTypeName));
        table.getColumns().add(priorityColumn());
        table.getColumns().add(column("Due", task -> task.getDueDate() == null ? "" : DATES.format(task.getDueDate())));
        table.getColumns().add(statusColumn());
        table.getColumns().add(assigneeColumn());
        table.getColumns().add(column("Depends on", this::dependencySummary));
        table.setRowFactory(view -> new TableRow<>() {
            @Override
            protected void updateItem(Task task, boolean emptyRow) {
                super.updateItem(task, emptyRow);
                getStyleClass().remove("overdue-row");
                if (task != null && !emptyRow && task.isOverdue()) {
                    getStyleClass().add("overdue-row");
                }
            }
        });
        table.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && table.getSelectionModel().getSelectedItem() != null) {
                editTask(table.getSelectionModel().getSelectedItem());
            }
        });
        table.setPlaceholder(new Label("No tasks match the current filters."));
        table.setFixedCellSize(34);
        table.setMinHeight(220);
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    private TableColumn<Task, String> titleColumn() {
        TableColumn<Task, String> column = column("Title", Task::getTitle);
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null) {
                    setText(null);
                    setTooltip(null);
                    return;
                }
                setText(item);
                setTooltip(new Tooltip(item));
            }
        });
        return column;
    }

    private TableColumn<Task, String> column(String title, java.util.function.Function<Task, String> value) {
        TableColumn<Task, String> column = new TableColumn<>(title);
        column.setCellValueFactory(data -> new SimpleStringProperty(value.apply(data.getValue())));
        return column;
    }

    private TableColumn<Task, String> priorityColumn() {
        TableColumn<Task, String> column = new TableColumn<>("Priority");
        column.setCellValueFactory(data -> new SimpleStringProperty(Integer.toString(data.getValue().getPriority())));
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
        return column;
    }

    private TableColumn<Task, String> statusColumn() {
        TableColumn<Task, String> column = new TableColumn<>("Status");
        column.setCellValueFactory(data -> new SimpleStringProperty(Labels.status(data.getValue().getStatus())));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Task task = getTableRow().getItem();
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

    private void refreshMemberFilter() {
        String previous = memberFilter.getValue();
        memberFilter.getItems().clear();
        memberFilter.getItems().add("All members");
        memberFilter.getItems().add("Unassigned");
        for (TeamMember member : workspace.members) {
            memberFilter.getItems().add(member.getName());
        }
        if (previous != null && memberFilter.getItems().contains(previous)) {
            memberFilter.setValue(previous);
        } else {
            memberFilter.setValue("All members");
        }
    }

    private void refreshTable() {
        Project project = current.get();
        refreshOverview(project);
        if (project == null) {
            table.getItems().clear();
            empty.setText("Select a project to see its tasks.");
            return;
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
        if ("Priority".equals(sortChoice.getValue())) {
            // Highest priority first is the natural "descending" order for urgency.
            tasks = workspace.taskService.sortByPriority(tasks);
            if ("Ascending".equals(sortOrder.getValue())) {
                tasks = reverseCopy(tasks);
            }
        } else {
            // Earliest due date first is ascending.
            tasks = workspace.taskService.sortByDueDate(tasks);
            if ("Descending".equals(sortOrder.getValue())) {
                tasks = reverseCopy(tasks);
            }
        }
        UUID selectedId = table.getSelectionModel().getSelectedItem() == null
                ? null : table.getSelectionModel().getSelectedItem().getId();
        table.getItems().setAll(tasks);
        if (selectedId != null) {
            tasks.stream()
                    .filter(task -> task.getId().equals(selectedId))
                    .findFirst()
                    .ifPresent(task -> table.getSelectionModel().select(task));
        }
        int total = project.getTasks().size();
        if (total == 0) {
            empty.setText("This project has no tasks yet.");
        } else if (tasks.isEmpty()) {
            empty.setText("No tasks match the current filters.");
        } else {
            empty.setText("Showing " + tasks.size() + " of " + total + " tasks"
                    + (tasks.stream().anyMatch(Task::isOverdue) ? ". Overdue rows are highlighted." : "."));
        }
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
        if (value == null || value.startsWith("All")) {
            return null;
        }
        return Integer.valueOf(value);
    }

    private UUID selectedMemberId() {
        String value = memberFilter.getValue();
        if (value == null || "All members".equals(value) || "Unassigned".equals(value)) {
            return null;
        }
        for (TeamMember member : workspace.members) {
            if (member.getName().equals(value)) {
                return member.getId();
            }
        }
        return null;
    }

    private TableColumn<Task, String> assigneeColumn() {
        TableColumn<Task, String> column = new TableColumn<>("Assignee");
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

    private String assigneeName(Task task) {
        TeamMember member = workspace.eprms.findMember(task.getAssigneeId());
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

    private String dependencySummary(Task task) {
        Project project = current.get();
        if (project == null || task.getDependsOn().isEmpty()) {
            return "—";
        }
        List<String> titles = new java.util.ArrayList<>();
        for (UUID id : task.getDependsOn()) {
            Task other = project.findTask(id);
            titles.add(other == null ? "?" : other.getTitle());
        }
        return String.join(", ", titles);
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

    private static List<Task> reverseCopy(List<Task> tasks) {
        List<Task> copy = new ArrayList<>(tasks);
        Collections.reverse(copy);
        return copy;
    }

    private void deleteSelected() {
        Task task = table.getSelectionModel().getSelectedItem();
        Project project = current.get();
        if (task == null || project == null) {
            return;
        }
        if (!Dialogs.confirm(root.getScene().getWindow(), "Delete task",
                "Delete \"" + task.getTitle() + "\"?")) {
            return;
        }
        workspace.eprms.deleteTask(project.getId(), task.getId());
        workspace.saveInBackground();
        refreshTable();
    }

    private void editTask(Task existing) {
        Project project = current.get();
        if (project == null) {
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "Add task" : "Edit task");
        dialog.initOwner(root.getScene().getWindow());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField title = new TextField(existing == null ? "" : existing.getTitle());
        ComboBox<String> type = new ComboBox<>();
        type.getItems().addAll("Feature", "Bug");
        type.setValue(existing instanceof BugTask ? "Bug" : "Feature");

        TextField area = new TextField(existing instanceof FeatureTask feature ? feature.getFeatureArea() : "");
        ComboBox<Severity> severity = new ComboBox<>();
        severity.getItems().addAll(Severity.values());
        severity.setButtonCell(severityCell());
        severity.setCellFactory(list -> severityCell());
        severity.setValue(existing instanceof BugTask bug ? bug.getSeverity() : Severity.MEDIUM);

        int startingPriority = existing == null ? 3 : existing.getPriority();
        Spinner<Integer> priority = new Spinner<>();
        priority.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 5, startingPriority));
        priority.setEditable(true);

        DatePicker due = new DatePicker(existing == null ? LocalDate.now().plusDays(7) : existing.getDueDate());
        ComboBox<TaskStatus> status = new ComboBox<>();
        status.getItems().addAll(TaskStatus.values());
        status.setButtonCell(statusCell());
        status.setCellFactory(list -> statusCell());
        status.setValue(existing == null ? TaskStatus.TO_DO : existing.getStatus());

        ComboBox<TeamMember> assignee = new ComboBox<>();
        assignee.getItems().add(null);
        assignee.getItems().addAll(workspace.members);
        assignee.setButtonCell(memberCell());
        assignee.setCellFactory(list -> memberCell());
        assignee.setValue(existing == null ? null : workspace.eprms.findMember(existing.getAssigneeId()));

        VBox dependencyBox = new VBox(4);
        for (Task candidate : project.getTasks()) {
            if (existing != null && candidate.getId().equals(existing.getId())) {
                continue;
            }
            CheckBox box = new CheckBox(candidate.getTitle());
            box.setUserData(candidate.getId());
            if (existing != null && existing.getDependsOn().contains(candidate.getId())) {
                box.setSelected(true);
            }
            dependencyBox.getChildren().add(box);
        }
        if (dependencyBox.getChildren().isEmpty()) {
            dependencyBox.getChildren().add(new Label("No other tasks in this project."));
        }
        ScrollPane dependencyScroll = new ScrollPane(dependencyBox);
        dependencyScroll.setFitToWidth(true);
        dependencyScroll.setPrefHeight(120);

        Label feedback = new Label();
        feedback.getStyleClass().add("error-text");

        VBox form = new VBox(8,
                Dialogs.fieldRow("Title", title),
                Dialogs.fieldRow("Type", type),
                Dialogs.fieldRow("Feature area", area),
                Dialogs.fieldRow("Severity", severity),
                Dialogs.fieldRow("Priority", priority),
                Dialogs.fieldRow("Due date", due),
                Dialogs.fieldRow("Status", status),
                Dialogs.fieldRow("Assignee", assignee),
                new Label("Depends on"),
                dependencyScroll,
                feedback);
        form.setPadding(new Insets(8));
        Runnable toggleType = () -> {
            boolean feature = "Feature".equals(type.getValue());
            area.setVisible(feature);
            area.setManaged(feature);
            severity.setVisible(!feature);
            severity.setManaged(!feature);
        };
        type.setOnAction(event -> toggleType.run());
        toggleType.run();

        dialog.getDialogPane().setContent(form);
        Button ok = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String error = validate(title.getText(), type.getValue(), area.getText(),
                    severity.getValue(), due.getValue(), priority.getValue());
            if (error != null) {
                feedback.setText(error);
                event.consume();
            }
        });

        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }

        Set<UUID> dependsOn = new HashSet<>();
        for (var node : dependencyBox.getChildren()) {
            if (node instanceof CheckBox box && box.isSelected() && box.getUserData() instanceof UUID id) {
                dependsOn.add(id);
            }
        }
        UUID id = existing == null ? UUID.randomUUID() : existing.getId();
        TaskStatus chosenStatus = status.getValue();
        UUID assigneeId = assignee.getValue() == null ? null : assignee.getValue().getId();
        Task proposed;
        if ("Bug".equals(type.getValue())) {
            proposed = new BugTask(id, title.getText(), priority.getValue(), due.getValue(),
                    chosenStatus, assigneeId, severity.getValue(), dependsOn);
        } else {
            proposed = new FeatureTask(id, title.getText(), priority.getValue(), due.getValue(),
                    chosenStatus, assigneeId, area.getText(), dependsOn);
        }

        try {
            if (existing == null) {
                workspace.eprms.addTask(project.getId(), proposed);
            } else {
                workspace.eprms.updateTask(project.getId(), proposed);
            }
            workspace.dependencies.workingOrder(project.getTasks());
        } catch (CircularDependencyException ex) {
            if (existing == null) {
                workspace.eprms.deleteTask(project.getId(), proposed.getId());
            } else {
                workspace.eprms.updateTask(project.getId(), existing);
            }
            Dialogs.warn(root.getScene().getWindow(), "Circular dependency", ex.getMessage());
            return;
        } catch (RuntimeException ex) {
            workspace.eprms.logFailure("Could not save task", ex);
            Dialogs.warn(root.getScene().getWindow(), "Task not saved", ex.getMessage());
            return;
        }

        workspace.saveInBackground();
        refreshTable();
    }

    private static String validate(String title, String type, String area, Severity severity,
                                   LocalDate due, Integer priority) {
        if (title == null || title.isBlank()) {
            return "Enter a title.";
        }
        if (due == null) {
            return "Choose a due date.";
        }
        if (priority == null || priority < 1 || priority > 5) {
            return "Priority must be between 1 and 5.";
        }
        if ("Feature".equals(type) && (area == null || area.isBlank())) {
            return "Enter the feature area.";
        }
        if ("Bug".equals(type) && severity == null) {
            return "Choose a severity.";
        }
        return null;
    }

    private static javafx.scene.control.ListCell<TeamMember> memberCell() {
        return new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(TeamMember member, boolean emptyCell) {
                super.updateItem(member, emptyCell);
                if (emptyCell) {
                    setText(null);
                } else if (member == null) {
                    setText("Unassigned");
                } else {
                    setText(member.getName());
                }
            }
        };
    }

    private static javafx.scene.control.ListCell<TaskStatus> statusCell() {
        return new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(TaskStatus value, boolean emptyCell) {
                super.updateItem(value, emptyCell);
                setText(emptyCell ? null : Labels.status(value));
            }
        };
    }

    private static javafx.scene.control.ListCell<Severity> severityCell() {
        return new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Severity value, boolean emptyCell) {
                super.updateItem(value, emptyCell);
                setText(emptyCell ? null : Labels.severity(value));
            }
        };
    }
}
