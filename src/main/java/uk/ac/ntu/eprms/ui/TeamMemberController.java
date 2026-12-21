package uk.ac.ntu.eprms.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import uk.ac.ntu.eprms.domain.Project;
import uk.ac.ntu.eprms.domain.Task;
import uk.ac.ntu.eprms.domain.TeamMember;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Team list with workload, summary cards, and the tasks assigned to the selected member.
 */
public final class TeamMemberController {

    private final Workspace workspace;
    private final TableView<TeamMember> table = new TableView<>();
    private final ListView<String> assigned = new ListView<>();
    private final Label summary = new Label("Select a member to see their tasks.");
    private final Label statMembers = new Label();
    private final Label statActive = new Label();
    private final Label statInactive = new Label();
    private final Label statRoles = new Label();
    private final BorderPane root = new BorderPane();

    public TeamMemberController(Workspace workspace) {
        this.workspace = workspace;
        build();
    }

    public Parent getRoot() {
        return root;
    }

    public void refresh() {
        UUID selectedId = table.getSelectionModel().getSelectedItem() == null
                ? null : table.getSelectionModel().getSelectedItem().getId();
        table.getItems().setAll(workspace.members);
        if (selectedId != null) {
            workspace.members.stream()
                    .filter(member -> member.getId().equals(selectedId))
                    .findFirst()
                    .ifPresent(member -> table.getSelectionModel().select(member));
        } else if (!workspace.members.isEmpty()) {
            table.getSelectionModel().selectFirst();
        }
        showAssigned(table.getSelectionModel().getSelectedItem());
        refreshSummaryCards();
        table.refresh();
    }

    private void build() {
        table.getColumns().add(nameColumn());
        table.getColumns().add(emailColumn());
        table.getColumns().add(roleColumn());
        table.getColumns().add(activeTasksColumn());
        table.getColumns().add(statusColumn());
        table.getColumns().add(actionsColumn());
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("No team members yet."));
        table.setFixedCellSize(44);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, value) -> showAssigned(value));

        Button add = new Button("+ Add Member");
        add.getStyleClass().add("primary-button");
        add.setOnAction(event -> editMember(null));

        Label heading = new Label("Team");
        heading.getStyleClass().add("section-title");
        Label subtitle = new Label("Manage team members and their roles");
        subtitle.getStyleClass().add("hint");
        VBox titleBlock = new VBox(2, heading, subtitle);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, titleBlock, spacer, add);
        header.setAlignment(Pos.CENTER_LEFT);

        HBox stats = new HBox(10,
                metricBox("Team members", statMembers, "metric-total"),
                metricBox("Active members", statActive, "metric-progress"),
                metricBox("Inactive members", statInactive, "metric-muted"),
                metricBox("Total roles", statRoles, "metric-done"));
        stats.getStyleClass().add("overview-stats");

        summary.getStyleClass().add("hint");
        assigned.getStyleClass().add("assigned-list");
        assigned.setPrefHeight(140);
        Label assignedHeading = new Label("Assigned tasks");
        assignedHeading.getStyleClass().add("subsection-title");
        VBox assignedCard = new VBox(8, assignedHeading, summary, assigned);
        assignedCard.getStyleClass().add("team-assigned-card");

        VBox top = new VBox(12, header);
        VBox bottom = new VBox(10, stats, assignedCard);
        root.setTop(top);
        root.setCenter(table);
        root.setBottom(bottom);
        BorderPane.setMargin(top, new Insets(0, 0, 10, 0));
        BorderPane.setMargin(bottom, new Insets(10, 0, 0, 0));
        root.getStyleClass().add("content");
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    private TableColumn<TeamMember, String> nameColumn() {
        TableColumn<TeamMember, String> column = new TableColumn<>("Name");
        column.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getName()));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                TeamMember member = getTableRow().getItem();
                Label avatar = new Label(initials(member.getName()));
                avatar.getStyleClass().addAll("assignee-avatar", avatarTone(member.getId()));
                Label name = new Label(member.getName());
                name.getStyleClass().add("team-member-name");
                HBox row = new HBox(10, avatar, name);
                row.setAlignment(Pos.CENTER_LEFT);
                setGraphic(row);
                setText(null);
            }
        });
        return column;
    }

    private TableColumn<TeamMember, String> emailColumn() {
        TableColumn<TeamMember, String> column = new TableColumn<>("Email");
        column.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getEmail()));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label mark = new Label("✉");
                mark.getStyleClass().add("email-mark");
                Label email = new Label(item);
                HBox row = new HBox(8, mark, email);
                row.setAlignment(Pos.CENTER_LEFT);
                setGraphic(row);
                setText(null);
            }
        });
        return column;
    }

    private TableColumn<TeamMember, String> roleColumn() {
        TableColumn<TeamMember, String> column = new TableColumn<>("Role");
        column.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getRole()));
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
                chip.getStyleClass().addAll("role-pill", roleTone(item));
                setGraphic(chip);
                setText(null);
            }
        });
        return column;
    }

    private TableColumn<TeamMember, String> activeTasksColumn() {
        TableColumn<TeamMember, String> column = new TableColumn<>("Active tasks");
        column.setCellValueFactory(data -> new SimpleStringProperty(Long.toString(activeCount(data.getValue()))));
        column.setMaxWidth(110);
        column.setMinWidth(90);
        return column;
    }

    private TableColumn<TeamMember, String> statusColumn() {
        TableColumn<TeamMember, String> column = new TableColumn<>("Status");
        column.setCellValueFactory(data -> new SimpleStringProperty(
                isBusy(data.getValue()) ? "Active" : "Inactive"));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(item);
                badge.getStyleClass().add("Active".equals(item) ? "badge-active" : "badge-inactive");
                setGraphic(badge);
                setText(null);
            }
        });
        column.setMaxWidth(110);
        column.setMinWidth(90);
        return column;
    }

    private TableColumn<TeamMember, String> actionsColumn() {
        TableColumn<TeamMember, String> column = new TableColumn<>("Actions");
        column.setCellValueFactory(data -> new SimpleStringProperty(""));
        column.setCellFactory(col -> new TableCell<>() {
            private final MenuButton menu = new MenuButton("⋯");

            {
                menu.getStyleClass().add("icon-menu-button");
                MenuItem edit = new MenuItem("Edit member");
                MenuItem delete = new MenuItem("Delete member");
                edit.setOnAction(event -> {
                    TeamMember member = getTableRow() == null ? null : getTableRow().getItem();
                    if (member != null) {
                        editMember(member);
                    }
                });
                delete.setOnAction(event -> {
                    if (getTableRow() != null && getTableRow().getItem() != null) {
                        table.getSelectionModel().select(getTableRow().getItem());
                        deleteSelected();
                    }
                });
                menu.getItems().addAll(edit, delete);
            }

            @Override
            protected void updateItem(String item, boolean emptyCell) {
                super.updateItem(item, emptyCell);
                if (emptyCell || getTableRow() == null || getTableRow().getItem() == null) {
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

    private static VBox metricBox(String caption, Label value, String style) {
        Label captionLabel = new Label(caption);
        captionLabel.getStyleClass().add("metric-caption");
        value.getStyleClass().add("metric-value");
        VBox box = new VBox(2, captionLabel, value);
        box.getStyleClass().addAll("metric-box", style);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private void refreshSummaryCards() {
        int total = workspace.members.size();
        long active = workspace.members.stream().filter(this::isBusy).count();
        Set<String> roles = new HashSet<>();
        for (TeamMember member : workspace.members) {
            roles.add(member.getRole().toLowerCase());
        }
        statMembers.setText(Integer.toString(total));
        statActive.setText(Long.toString(active));
        statInactive.setText(Long.toString(total - active));
        statRoles.setText(Integer.toString(roles.size()));
    }

    private boolean isBusy(TeamMember member) {
        return activeCount(member) > 0;
    }

    private long activeCount(TeamMember member) {
        Map<UUID, Long> counts = workspace.statistics.activeTasksByMember(workspace.eprms.allTasks());
        return counts.getOrDefault(member.getId(), 0L);
    }

    private void showAssigned(TeamMember member) {
        assigned.getItems().clear();
        if (member == null) {
            summary.setText("Select a member to see their tasks.");
            return;
        }
        var tasks = workspace.eprms.tasksForMember(member.getId());
        summary.setText(member.getName() + " has " + activeCount(member)
                + " active task(s) and " + tasks.size() + " task(s) in total.");
        if (tasks.isEmpty()) {
            assigned.getItems().add("No tasks assigned.");
            return;
        }
        for (Task task : tasks) {
            assigned.getItems().add(task.getTitle() + "  ·  " + projectName(task)
                    + "  ·  " + Labels.status(task.getStatus())
                    + "  ·  due " + task.getDueDate());
        }
    }

    private String projectName(Task task) {
        for (Project project : workspace.projects) {
            if (project.findTask(task.getId()) != null) {
                return project.getName();
            }
        }
        return "Unknown project";
    }

    private void deleteSelected() {
        TeamMember member = table.getSelectionModel().getSelectedItem();
        if (member == null) {
            return;
        }
        if (workspace.eprms.memberHasTasks(member.getId())) {
            Dialogs.warn(root.getScene().getWindow(), "Member still has tasks",
                    "Reassign or delete " + member.getName() + "'s tasks before removing them.");
            return;
        }
        if (!Dialogs.confirm(root.getScene().getWindow(), "Delete member",
                "Delete " + member.getName() + "?")) {
            return;
        }
        workspace.eprms.deleteMember(member.getId());
        workspace.refreshFromService();
        workspace.saveInBackground();
        refresh();
    }

    private void editMember(TeamMember existing) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "New member" : "Edit member");
        dialog.initOwner(root.getScene().getWindow());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField name = new TextField(existing == null ? "" : existing.getName());
        TextField email = new TextField(existing == null ? "" : existing.getEmail());
        TextField role = new TextField(existing == null ? "" : existing.getRole());
        Label feedback = new Label();
        feedback.getStyleClass().add("error-text");
        VBox form = new VBox(8,
                Dialogs.fieldRow("Name", name),
                Dialogs.fieldRow("Email", email),
                Dialogs.fieldRow("Role", role),
                feedback);
        form.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(form);

        Button ok = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String error = check(name.getText(), email.getText(), role.getText());
            if (error != null) {
                feedback.setText(error);
                event.consume();
            }
        });
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        try {
            if (existing == null) {
                workspace.eprms.addMember(name.getText(), email.getText(), role.getText());
            } else {
                workspace.eprms.updateMember(existing.getId(), name.getText(), email.getText(), role.getText());
            }
        } catch (RuntimeException ex) {
            Dialogs.warn(root.getScene().getWindow(), "Member not saved", ex.getMessage());
            return;
        }
        workspace.refreshFromService();
        workspace.saveInBackground();
        refresh();
    }

    private static String check(String name, String email, String role) {
        if (name == null || name.isBlank()) {
            return "Enter a name.";
        }
        if (role == null || role.isBlank()) {
            return "Enter a role.";
        }
        if (email == null || !email.contains("@") || !email.substring(email.indexOf('@') + 1).contains(".")) {
            return "Enter an email like name@company.com.";
        }
        return null;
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

    private static String avatarTone(UUID id) {
        int tone = Math.floorMod(id.hashCode(), 4);
        return "avatar-tone-" + tone;
    }

    private static String roleTone(String role) {
        int tone = Math.floorMod(role.toLowerCase().hashCode(), 4);
        return "role-pill-" + tone;
    }
}
