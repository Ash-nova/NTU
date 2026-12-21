package uk.ac.ntu.eprms.ui;

import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.ProjectDisplayStatus;

import java.util.Locale;
import java.util.UUID;

/**
 * Left-hand project list and the task pane for the project that is selected.
 */
public final class ProjectListController {

    private final Workspace workspace;
    private final ListView<Project> projects = new ListView<>();
    private final FilteredList<Project> filteredProjects;
    private final TaskDetailController tasks;
    private final BorderPane root = new BorderPane();
    private final VBox side = new VBox(10);
    private final Label countBadge = new Label();
    private final TextField projectSearch = new TextField();
    private boolean panelCollapsed;

    public ProjectListController(Workspace workspace) {
        this.workspace = workspace;
        this.filteredProjects = new FilteredList<>(workspace.projects, project -> true);
        this.tasks = new TaskDetailController(workspace);
        this.tasks.setPanelCollapseHandler(this::togglePanel);
        build();
    }

    public Parent getRoot() {
        return root;
    }

    public void refresh() {
        UUID selectedId = projects.getSelectionModel().getSelectedItem() == null
                ? null : projects.getSelectionModel().getSelectedItem().getId();
        applyProjectFilter();
        updateCountBadge();
        if (selectedId != null) {
            filteredProjects.stream()
                    .filter(project -> project.getId().equals(selectedId))
                    .findFirst()
                    .ifPresent(project -> projects.getSelectionModel().select(project));
        } else if (!filteredProjects.isEmpty() && projects.getSelectionModel().getSelectedItem() == null) {
            projects.getSelectionModel().selectFirst();
        }
        tasks.show(projects.getSelectionModel().getSelectedItem());
    }

    /**
     * Selects the project with this id after the list has been refreshed.
     *
     * @param projectId project to open; ignored when null or missing
     */
    public void selectProject(UUID projectId) {
        if (projectId == null) {
            return;
        }
        workspace.projects.stream()
                .filter(project -> project.getId().equals(projectId))
                .findFirst()
                .ifPresent(project -> {
                    projects.getSelectionModel().select(project);
                    if (panelCollapsed) {
                        togglePanel();
                    }
                });
    }

    private void build() {
        projects.setItems(filteredProjects);
        projects.getStyleClass().add("project-list");
        projects.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Project project, boolean empty) {
                super.updateItem(project, empty);
                if (empty || project == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                int count = project.getTasks().size();
                Label icon = new Label("▤");
                icon.getStyleClass().add("project-card-icon");

                Label name = new Label(project.getName());
                name.getStyleClass().add("project-list-name");
                Label meta = new Label(count + (count == 1 ? " task" : " tasks"));
                meta.getStyleClass().add("project-list-meta");

                Label status = statusBadge(project.displayStatus());

                HBox titleRow = new HBox(8, name, status);
                titleRow.setAlignment(Pos.CENTER_LEFT);
                VBox text = new VBox(2, titleRow, meta);
                HBox card = new HBox(10, icon, text);
                card.setAlignment(Pos.CENTER_LEFT);
                setGraphic(card);
                setText(null);
            }
        });
        projects.getSelectionModel().selectedItemProperty().addListener((obs, old, value) -> {
            tasks.show(value);
            if (value == null) {
                workspace.windowTitle.set("EPRMS");
            } else {
                workspace.windowTitle.set("EPRMS — " + value.getName());
            }
        });

        projectSearch.setPromptText("Search projects…");
        projectSearch.getStyleClass().add("project-search");
        projectSearch.textProperty().addListener((obs, old, value) -> {
            applyProjectFilter();
            updateCountBadge();
        });

        Button add = new Button("+ New Project");
        add.getStyleClass().add("primary-button");
        add.setMaxWidth(Double.MAX_VALUE);
        add.setOnAction(event -> editProject(null));

        MenuItem editItem = new MenuItem("Edit project");
        MenuItem deleteItem = new MenuItem("Delete project");
        editItem.setOnAction(event -> editProject(projects.getSelectionModel().getSelectedItem()));
        deleteItem.setOnAction(event -> deleteSelected());
        MenuButton more = new MenuButton("⋯");
        more.getStyleClass().add("icon-menu-button");
        more.getItems().addAll(editItem, deleteItem);
        more.disableProperty().bind(projects.getSelectionModel().selectedItemProperty().isNull());

        Label heading = new Label("Projects");
        heading.getStyleClass().add("section-title");
        countBadge.getStyleClass().add("count-badge");
        updateCountBadge();
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, heading, spacer, countBadge);
        header.setAlignment(Pos.CENTER_LEFT);

        HBox actions = new HBox(8, add, more);
        actions.getStyleClass().add("project-list-actions");
        HBox.setHgrow(add, Priority.ALWAYS);

        side.getChildren().setAll(header, projectSearch, projects, actions);
        side.getStyleClass().add("project-panel");
        side.setPrefWidth(240);
        side.setMinWidth(220);
        side.setMaxWidth(260);
        VBox.setVgrow(projects, Priority.ALWAYS);

        root.setLeft(side);
        root.setCenter(tasks.getRoot());
        root.getStyleClass().add("content");
        BorderPane.setMargin(side, new Insets(0, 14, 0, 0));
        tasks.setPanelCollapsed(false);
    }

    private void togglePanel() {
        panelCollapsed = !panelCollapsed;
        side.setVisible(!panelCollapsed);
        side.setManaged(!panelCollapsed);
        if (panelCollapsed) {
            BorderPane.setMargin(side, Insets.EMPTY);
        } else {
            BorderPane.setMargin(side, new Insets(0, 14, 0, 0));
        }
        tasks.setPanelCollapsed(panelCollapsed);
    }

    private void applyProjectFilter() {
        String query = projectSearch.getText() == null
                ? "" : projectSearch.getText().trim().toLowerCase(Locale.ROOT);
        filteredProjects.setPredicate(project -> query.isEmpty()
                || project.getName().toLowerCase(Locale.ROOT).contains(query));
    }

    private void updateCountBadge() {
        int count = filteredProjects.size();
        countBadge.setText(count + (count == 1 ? " project" : " projects"));
    }

    static Label statusBadge(ProjectDisplayStatus status) {
        Label badge = new Label(switch (status) {
            case COMPLETED -> "Completed";
            case ACTIVE -> "Active";
            case INACTIVE -> "Inactive";
        });
        badge.getStyleClass().add(switch (status) {
            case COMPLETED -> "badge-completed";
            case ACTIVE -> "badge-active";
            case INACTIVE -> "badge-inactive";
        });
        return badge;
    }

    private void deleteSelected() {
        Project project = projects.getSelectionModel().getSelectedItem();
        if (project == null) {
            return;
        }
        if (!Dialogs.confirm(root.getScene().getWindow(), "Delete project",
                "Delete \"" + project.getName() + "\" and all of its tasks?")) {
            return;
        }
        workspace.eprms.deleteProject(project.getId());
        workspace.refreshFromService();
        workspace.saveInBackground();
        refresh();
    }

    private void editProject(Project existing) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "New project" : "Edit project");
        dialog.initOwner(root.getScene().getWindow());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField name = new TextField(existing == null ? "" : existing.getName());
        TextArea description = new TextArea(existing == null ? "" : existing.getDescription());
        description.setPrefRowCount(4);
        ComboBox<String> status = new ComboBox<>();
        status.getItems().addAll("Active", "Inactive");
        status.setValue(existing == null || existing.isActive() ? "Active" : "Inactive");
        Label feedback = new Label();
        feedback.getStyleClass().add("error-text");
        VBox form = new VBox(8,
                Dialogs.fieldRow("Name", name),
                Dialogs.fieldRow("Description", description),
                Dialogs.fieldRow("Status", status),
                feedback);
        form.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(form);

        Button ok = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            if (name.getText() == null || name.getText().isBlank()) {
                feedback.setText("Enter a project name.");
                event.consume();
            }
        });
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }

        boolean active = "Active".equals(status.getValue());
        UUID id;
        if (existing == null) {
            id = workspace.eprms.addProject(name.getText(), description.getText(), active).getId();
        } else {
            id = existing.getId();
            workspace.eprms.updateProject(id, name.getText(), description.getText(), active);
        }
        workspace.refreshFromService();
        workspace.saveInBackground();
        refresh();
        workspace.projects.stream()
                .filter(project -> project.getId().equals(id))
                .findFirst()
                .ifPresent(project -> projects.getSelectionModel().select(project));
    }
}
