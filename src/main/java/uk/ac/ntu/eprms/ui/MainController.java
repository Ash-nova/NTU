package uk.ac.ntu.eprms.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Root layout: navigation on the left, the current screen in the centre, status along the bottom.
 */
public final class MainController {

    private final Workspace workspace;
    private final ProjectListController projects;
    private final TeamMemberController team;
    private final SearchController search;
    private final StatisticsController statistics;
    private final NextTasksController nextTasks;
    private final BorderPane root = new BorderPane();
    private final Button projectsButton = navButton("▣", "Projects");
    private final Button teamButton = navButton("☰", "Team");
    private final Button searchButton = navButton("⌕", "Search");
    private final Button statisticsButton = navButton("▦", "Statistics");
    private final Button nextButton = navButton("▸", "Next tasks");

    public MainController(Workspace workspace) {
        this.workspace = workspace;
        this.projects = new ProjectListController(workspace);
        this.team = new TeamMemberController(workspace);
        this.search = new SearchController(workspace);
        this.statistics = new StatisticsController(workspace);
        this.nextTasks = new NextTasksController(workspace);
        build();
    }

    public Parent getRoot() {
        return root;
    }

    public void load() {
        workspace.loadInBackground(this::refreshCurrent);
    }

    private void build() {
        Label brand = new Label("EPRMS");
        brand.getStyleClass().add("brand");
        Label tag = new Label("Projects and tasks");
        tag.getStyleClass().add("sidebar-tag");

        projectsButton.setOnAction(event -> show(projects.getRoot(), projectsButton, projects::refresh));
        teamButton.setOnAction(event -> show(team.getRoot(), teamButton, team::refresh));
        searchButton.setOnAction(event -> show(search.getRoot(), searchButton, search::refresh));
        statisticsButton.setOnAction(event -> show(statistics.getRoot(), statisticsButton, statistics::refresh));
        nextButton.setOnAction(event -> show(nextTasks.getRoot(), nextButton, nextTasks::refresh));

        VBox side = new VBox(6, brand, tag, projectsButton, teamButton, searchButton,
                nextButton, statisticsButton);
        side.getStyleClass().add("sidebar");
        side.setPrefWidth(158);
        side.setMinWidth(158);
        side.setMaxWidth(158);

        Label status = new Label();
        status.textProperty().bind(workspace.status);
        status.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(status, Priority.ALWAYS);

        Button save = new Button("Save");
        save.setOnAction(event -> workspace.saveInBackground());

        HBox statusBar = new HBox(12, status, save);
        statusBar.setAlignment(Pos.CENTER_LEFT);
        statusBar.getStyleClass().add("status-bar");
        statusBar.setPadding(new Insets(6, 12, 6, 12));

        root.setLeft(side);
        root.setBottom(statusBar);
        workspace.openProjectRequest.addListener((obs, oldId, projectId) -> {
            if (projectId != null) {
                show(projects.getRoot(), projectsButton, () -> {
                    projects.refresh();
                    projects.selectProject(projectId);
                });
                workspace.openProjectRequest.set(null);
            }
        });
        show(projects.getRoot(), projectsButton, projects::refresh);
    }

    private void show(Parent view, Button selected, Runnable refresh) {
        for (Button button : new Button[] {
                projectsButton, teamButton, searchButton, statisticsButton, nextButton}) {
            button.getStyleClass().remove("nav-selected");
        }
        if (!selected.getStyleClass().contains("nav-selected")) {
            selected.getStyleClass().add("nav-selected");
        }
        root.setCenter(view);
        refresh.run();
    }

    private void refreshCurrent() {
        Parent center = (Parent) root.getCenter();
        if (center == projects.getRoot()) {
            projects.refresh();
        } else if (center == team.getRoot()) {
            team.refresh();
        } else if (center == search.getRoot()) {
            search.refresh();
        } else if (center == statistics.getRoot()) {
            statistics.refresh();
        } else if (center == nextTasks.getRoot()) {
            nextTasks.refresh();
        }
    }

    private static Button navButton(String icon, String text) {
        Label mark = new Label(icon);
        mark.getStyleClass().add("nav-icon");
        Button button = new Button(text);
        button.setGraphic(mark);
        button.getStyleClass().add("nav-button");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        return button;
    }
}
