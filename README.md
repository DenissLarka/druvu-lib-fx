# druvu-lib-fx

[![CI](https://github.com/DenissLarka/druvu-lib-fx/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/DenissLarka/druvu-lib-fx/actions/workflows/ci.yml)
[![Maven GitHub Publish](https://github.com/DenissLarka/druvu-lib-fx/actions/workflows/maven-github-publish.yml/badge.svg)](https://github.com/DenissLarka/druvu-lib-fx/actions/workflows/maven-github-publish.yml)
[![Release](https://img.shields.io/github/v/release/DenissLarka/druvu-lib-fx?label=GitHub%20Packages&color=blue)](https://github.com/DenissLarka/druvu-lib-fx/packages)
![Java](https://img.shields.io/badge/Java-27%20(FX)-blue)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)

JavaFX application toolkit for [druvu](https://druvu.com) desktop apps — **a library, not a
framework**: the app owns `Application`, `Stage`, `Scene` and its layout; every toolkit capability
is opt-in. Nothing here requires implementing a toolkit interface to start an app.

## Modules

| Module                 | What                                                                          |
|------------------------|-------------------------------------------------------------------------------|
| `druvu-lib-fx`         | The toolkit (JPMS module `com.druvu.lib.fx`)                                  |
| `druvu-lib-fx-updater` | Self-update for an installed app, no JavaFX inside (`com.druvu.lib.fx.updater`); the toolkit brings it along |
| `druvu-lib-fx-example` | **Market Watch** — showcase app exercising every toolkit API. Never deployed. |

## What's in the toolkit

| Package  | Capability                                                                                    |
|----------|-----------------------------------------------------------------------------------------------|
| `bus`    | In-app event bus with selectable delivery — caller, FX thread, async (`FxBus`)                |
| `exec`   | Background tasks on virtual threads, with lifecycle and progress events (`FxExec`, `TaskEvent`, `TaskProgress`) |
| `dock`   | Docking layout, vendored from [DockFX](https://github.com/RobertBColton/DockFX) (MPL-2.0) and made jlink-clean — see [NOTICE.md](NOTICE.md); `DockLayout` + `DockLayoutPersistence` keep the workspace across runs and put a hidden panel back where it was |
| `status` | Status-bar model: running tasks, the last activity, the progress of a task that reports it (`StatusBarModel`) |
| `auth`   | Self-contained sign-in control with a pluggable backend (`LoginPane`, `Authenticator`)        |
| `prefs`  | Per-app home directory, properties-backed preferences, window geometry that reopens where it was — or on a screen, when the display it was on is gone; a save-on-change that a quit does not lose (`AppHome`, `Prefs`, `WindowGeometry`, `DelayedSave`) |
| `notify` | Toast notifications — info/success/warning/error, auto-dismiss; a toast raised before its window shows waits for it (`Notifications`) |
| `theme`  | Theme menu over [AtlantaFX](https://github.com/mkpaz/atlantafx) (MIT) — nine themes, AtlantaFX's seven plus druvu light and dark, persisted; the input controls are 32 px high in every one, and kit widgets follow the current one (`FxTheme`, `ThemeManager`, `KitStyles`) |
| `titlebar` | The app's own title bar: its name and its controls beside the system buttons, on JavaFX 27's `HeaderBar` (`TitleBar`) |
| `os`     | macOS application menu (About / Settings / Quit) and Finder open-file events, on plain `java.awt.Desktop` — declines quietly elsewhere (`DesktopHooks`); logging set up in one call, the output in the app's log folder when installed (`AppLogs`) |
| `update` | Self-update in one call — the offer with the release notes, the download in the status bar, the SHA-256 check, the install, the restart; the user's choices in the preferences (`Updates`) |
| `util`   | FX threading helpers (`FxThreads`) and a debounce, such as a search while the user types (`Debounce`) — every toolkit API states its threading contract in its terms |

## Quick start

A complete app: it keeps its theme and its window between runs, does its work off the FX thread
and reports back with a toast.

```java
// src/main/java/module-info.java
module com.example.hello {
    requires com.druvu.lib.fx; // brings javafx.controls and atlantafx.base with it
    exports com.example.hello to javafx.graphics; // JavaFX instantiates the Application subclass
}
```

```java
// src/main/java/com/example/hello/HelloApp.java
package com.example.hello;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.notify.Notifications;
import com.druvu.lib.fx.prefs.AppHome;
import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.lib.fx.prefs.WindowGeometry;
import com.druvu.lib.fx.theme.ThemeManager;
import com.druvu.lib.fx.util.FxThreads;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class HelloApp extends Application {

    private final FxExec exec = new FxExec();

    @Override
    public void start(Stage stage) {
        Prefs prefs = Prefs.in(AppHome.of("hello")); // ~/.druvu.com/hello/preferences.properties
        new ThemeManager(prefs).applyStored(); // first, before any toolkit widget exists
        Notifications toasts = new Notifications(stage);

        Button work = new Button("Do some work");
        work.setOnAction(event -> exec.run("Working", () -> Thread.sleep(1000)) // off the FX thread
                .thenRunAsync(() -> toasts.success("Done"), FxThreads.fxExecutor()));

        stage.setTitle("Hello");
        stage.setScene(new Scene(new StackPane(work), 400, 300));
        WindowGeometry.install(stage, prefs); // reopens where it was, always within reach
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
```

`AppHome home = AppHome.of("hello")` is the app's own folder, `~/.druvu.com/hello`; `of` creates it.
It is not a `Path` itself; these three return one: `home.root()` the folder, `home.file("notes.txt")` a
file inside it (not created), `home.dir("cache")` a folder inside it (created).

It needs **JDK 27 with JavaFX bundled** (e.g. Azul Zulu FX 27) and compiles at release 27
(`<maven.compiler.release>27</maven.compiler.release>`). JavaFX comes from the JDK, so there is no
JavaFX dependency to add — only the launcher plugin; run it with `mvn compile javafx:run`:

```xml
<plugin>
    <groupId>org.openjfx</groupId>
    <artifactId>javafx-maven-plugin</artifactId>
    <version>0.0.8</version>
    <configuration>
        <mainClass>com.example.hello/com.example.hello.HelloApp</mainClass>
    </configuration>
</plugin>
```

JavaFX comes from the JDK Maven runs on, a JavaFX-bundled build such as Azul Zulu FX (see Build): the
plugin and the dependency add no `org.openjfx` artifacts.

## Themes

`ThemeManager` applies a theme to every window of the app at once, and stores the choice in the app's
preferences under `ui.theme`. Call `applyStored()` once at start, on the FX thread, before any toolkit
widget exists. It applies the stored theme, or `FxTheme.DEFAULT` (Primer Light) when nothing is stored
yet; `applyStored(FxTheme.DRUVU_DARK)` starts on another one.

To let the user choose, call `apply(theme)`. The change shows at once, and it is stored, so the next
start's `applyStored()` brings it back. A picker over the nine themes (an `FxTheme` prints its display
name):

```java
import com.druvu.lib.fx.theme.FxTheme;
import com.druvu.lib.fx.theme.ThemeManager;
import javafx.scene.control.ComboBox;

ThemeManager themes = new ThemeManager(prefs);
themes.applyStored();

ComboBox<FxTheme> picker = new ComboBox<>();
picker.getItems().setAll(FxTheme.values());
picker.setValue(themes.current());
picker.valueProperty().addListener((property, previous, theme) -> {
    if (theme != null) {
        themes.apply(theme);
    }
});
```

Code that paints its own colours follows `themes.currentProperty()`, or asks `themes.isDark()`.
`new ThemeManager()` applies themes and stores nothing, for tests. AtlantaFX 3 has a class with the
same simple name, `atlantafx.base.theme.ThemeManager`; the one to import is
`com.druvu.lib.fx.theme.ThemeManager`.

Every theme gives buttons, text fields, combo boxes and date pickers one height, 32 px with the default 14 px
text, so a row of them lines up. A date picker is at least 161 px wide and a text field 56. To make one narrower,
set `-fx-min-width` in your own stylesheet: a `setMinWidth` made before the window shows is overridden.

## Title bar

`TitleBar` puts the app's name and its controls in the window's title area, beside the system buttons, so the
window needs no toolbar row. `build()` returns JavaFX's own `HeaderBar`, a node for the top of the scene:

```java
import com.druvu.lib.fx.titlebar.TitleBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HeaderBar;

// in start(), before stage.show()
HeaderBar titleBar = TitleBar.builder(stage)
        .title("Hello")
        .left(menuBar)             // after the title
        .center(tabs)              // centred on the whole window
        .right(search, connect)    // at the right end
        .followTheme(themes)       // the ThemeManager: the system buttons turn light or dark with the theme
        .build();

BorderPane root = new BorderPane(content);
root.setTop(titleBar);
```

Each of these calls is optional; `left`, `center` and `right` take any number of nodes. The bar is 41 px high, which
fits the themes' controls; `height(…)` changes it. The title and the blank parts of the bar drag the window, and the
controls stay clickable. A label or an icon of your own drags the window only once it is marked:
`HeaderBar.setDragType(label, HeaderDragType.DRAGGABLE_SUBTREE)` (both in `javafx.scene.layout`). Never mark a control.

Build the first bar before the window shows: `build()` gives the window the style `StageStyle.EXTENDED`, and a window
that already shows cannot change its style. From then on a new bar can replace it at any time, for example when a
sign-in screen gives way to the main one: build another, set it as the new root's top, and swap the screens with
`stage.getScene().setRoot(newRoot)`.

## Background work

`FxExec` runs work off the FX thread, each task on a new virtual thread. `run` (work without a result)
and `supply` (work that returns one) return at once, with a `CompletableFuture`. The work may throw
checked exceptions: `supply` takes a `Callable`, `run` a runnable whose `run()` throws `Exception`. The
title names the task in the status bar. The future completes on the worker thread, so the step that
touches the UI goes through `FxThreads.fxExecutor()`:

```java
exec.supply("Loading prices", () -> prices.load())       // runs on a virtual thread
        .whenCompleteAsync((loaded, failure) -> {          // runs on the FX thread
            if (failure == null) {
                table.getItems().setAll(loaded);
            } else {
                toasts.error("Loading prices failed: " + failure.getMessage());
            }
        }, FxThreads.fxExecutor());
```

A failure is whatever the work threw, an `Error` included. The future completes with it, the kit logs
it at `ERROR`, and an `FxExec` built with a bus publishes `TaskEvent.Failed`. A step attached to the
returned future gets that exception itself; a step further down a chain gets it wrapped in a
`CompletionException`. A `thenRunAsync` or `thenAcceptAsync` step does not run after a failure, so the
Quick start's toast stays silent then; a step that must report the failure uses `whenCompleteAsync` or
`exceptionally`.

Virtual threads never keep the JVM alive. When the last window closes, the app exits, and a task still
running stops half-way. Work that must finish, such as a save, is waited for in `stop()`.
`exec.close()` then interrupts what is still running and refuses new tasks:

```java
private CompletableFuture<Void> saving = CompletableFuture.completedFuture(null);

void save() {
    saving = exec.run("Saving", () -> document.save());
}

@Override
public void stop() {
    saving.exceptionally(failure -> null).join(); // let the save finish; a failure is in the log already
    exec.close();
}
```

Each save replaces `saving`. When saves can overlap, keep every future that must finish and wait for
all of them (`CompletableFuture.allOf`).

## Preferences

`Prefs` keeps text, numbers and flags by key in the app's `preferences.properties`: `get(key, fallback)` and
`put(key, value)` for text, and the same pair for `Int`, `Double` and `Boolean` (`getInt`, `putInt`, ...). Every `put`
writes the file at once, so there is no separate save call.

Many values that change together are put inside `saveOnce`. Nothing is written until it ends, and then the file is
written once, also when one of the changes throws:

```java
prefs.saveOnce(() -> {
    names.forEach((id, name) -> prefs.put("assets." + id + ".name", name)); // one write for the whole Map
});
```

For a value that changes many times a second, such as a text being typed, `DelayedSave` waits until nothing has
changed for 300 ms and then saves once. When the app quits first (`Platform.exit()`, Cmd+Q, the last window
closed), it saves on the quit, so `stop()` needs no code for it:

```java
import com.druvu.lib.fx.prefs.DelayedSave;

TextArea editor = new TextArea(prefs.get("notes.text", ""));
DelayedSave save = new DelayedSave(() -> prefs.put("notes.text", editor.getText()));
editor.textProperty().addListener(observable -> save.changed());
```

`saveNow()` saves without waiting. `new DelayedSave(Duration.millis(500), ...)` takes another delay, a
`javafx.util.Duration`. Use both classes on the FX thread. The save runs there too, except on the quit, when the FX
thread has ended: it may read a control's value, but it must be short and must never wait for the FX thread.

## Self-update

An installed app checks a release source, offers what is newer, downloads it with progress in the
status bar, verifies the SHA-256 the release publishes, hands the package to the operating system
and offers the restart. One builder, once the stage is showing; the Help menu gets the manual check.
`requires com.druvu.lib.fx` is enough: the kit requires the updater module transitively.

```java
import com.druvu.lib.fx.update.Updates;
import com.druvu.lib.fx.updater.github.GitHubReleases;

// in start(), after stage.show()
Updates updates = Updates.builder()
        .appName("Hello")                                       // the name the dialogs use
        .app(HelloApp.class)                                    // its module's version is the running version
        .source(GitHubReleases.of("your-github-user", "hello")) // the newest release and its assets
        .owner(stage)
        .prefs(prefs)
        .exec(exec)                                             // the check runs as a task: the status bar shows it
        .build();
updates.checkAtStart();                                         // quiet unless an update is there to offer
helpMenu.getItems().add(updates.checkForUpdatesMenuItem());     // "Check for Updates..."
```

The running version is the app module's, so the module must be compiled with one:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <configuration>
        <compilerArgs>
            <arg>--module-version=${project.version}</arg>
        </compilerArgs>
    </configuration>
</plugin>
```

The download shows wherever the app shows its tasks. `StatusBarModel` follows the app's `FxExec`
through the bus; a status strip binds to it, and the bar appears while a task reports progress:

```java
FxBus bus = new FxBus();
FxExec exec = new FxExec(bus);                  // publishes every task's events on the bus
StatusBarModel status = new StatusBarModel(bus);

Label message = new Label();
message.textProperty().bind(status.messageProperty());
ProgressBar bar = new ProgressBar();
bar.progressProperty().bind(status.progressProperty());
bar.visibleProperty().bind(status.progressingProperty());
HBox strip = new HBox(16, message, bar);        // the app's status strip, at the bottom of its layout
```

Any task reports the same way: `exec.run("import", progress -> { ...; progress.report(0.5); ... })`.

What the user decides stays in the app's preferences: `update.check` (the automatic check, on by
default; `updates.checkAtStartProperty()` binds a check box to it) and `update.skip` (a version never
to offer again).

The release source is a GitHub repository's releases: the tag is the version (`v1.2.0` or `1.2.0`),
the assets are the installer packages — `.msix`, `.dmg`, `.AppImage` — each with the SHA-256
GitHub publishes per asset. An asset without a digest is never installed. A public repository's
releases need no token.

A development run is not an installed copy, so `updates.available()` is false and nothing happens;
the Help-menu item says so. Installed copies are recognised by the installer's layout: the AppImage
runtime's `APPIMAGE` variable, the `.app` bundle around the Java runtime, Windows' `WindowsApps`
folder. For a packaged build that has no release yet, `-Ddruvu.updater.release=<URL>` (or the
environment variable `DRUVU_UPDATER_RELEASE`, for an installed app started from a shell) points the
source at a JSON file of the API's shape (`file:` works); `-Ddruvu.updater.off=true` (or
`DRUVU_UPDATER_OFF=true`) switches updates off for a run. The Market Watch showcase runs the whole conversation on a pretend installation:
`mvn -pl druvu-lib-fx-example javafx:run -Djavafx.args=--demo-updates`.

An installed app has no console; its output - the updater's lines included - goes to the app's log
folder when `main` starts with `AppLogs.setUp` (Logging, below).

The updater module (`com.druvu.lib.fx.updater`) has no JavaFX in it: `Updater`, `UpdateHost`,
`UpdateSettings` and `Installation` are the contract, so a console or another toolkit can host the
same conversation.

## Logging

One API, the JDK's: the kit and its updater log through `System.Logger`, and so can the app. The
backend is the JDK's own, `java.util.logging`; the kit requires that module, so every runtime image
built on the kit carries it, and no logging dependency ships. `main` sets it up in one call, before
anything logs:

```java
import com.druvu.lib.fx.os.AppLogs;
import com.druvu.lib.fx.prefs.AppHome;

public static void main(String[] args) {
    AppLogs.setUp(AppHome.of("hello"));
    launch(args);
}
```

One line per record, the stack trace under it when there is one:

```text
2026-10-31 14:02:03.123 INFO    com.druvu.lib.fx.update.Updates - Checking for updates
```

A development run keeps its console. An installed copy has none, so its output - the updater's lines
included - goes to `~/.druvu.com/hello/logs/hello-<date>.log`. `-Ddruvu.log=debug` sets the level
(any `System.Logger.Level` name; `INFO` by default). Below `INFO` it opens up druvu's own loggers
(`com.druvu.*`) only: the JDK's and the dependencies' stay at `INFO`, or a debug run would list every
trusted certificate as TLS starts. `-Ddruvu.log.file=true` sends a development run to the file too,
and a run that configures the backend itself (`-Djava.util.logging.config.file=...`) keeps its
configuration.

A dependency that logs through another API brings its own bridge to the JDK backend, at runtime
scope: `org.slf4j:slf4j-jdk14` for SLF4J, `org.apache.logging.log4j:log4j-to-jul` for the Log4j API.
Without its bridge, a facade prints in its own format to the console, or complains that it found no
provider. A dependency that brings an older `slf4j-api` wins over the bridge's otherwise, so exclude
the API from that dependency; a managed version does not reach a packaging pom downstream.

## Using it

**No compatibility promises:** this library exists for druvu products, and its API moves when
they need it to — a major version marks every break. Issues are welcome; support is best-effort.

## Installation (GitHub Packages)

The toolkit is published to **GitHub Packages** as `com.druvu:druvu-lib-fx`; it brings `druvu-lib-fx-updater` with it. Use **2.3.0 or newer**.
GitHub Packages needs authentication even for public packages, so Maven needs a token.

**1. Generate a GitHub Personal Access Token:**

Create a **classic** token with the single `read:packages` scope — nothing more is needed to
consume a public package.
[This link](https://github.com/settings/tokens/new?scopes=read:packages&description=maven-read-packages)
opens the form with the right type and scope pre-selected.

> Note: it must be a *classic* token. GitHub's token page defaults to the newer fine-grained
> tokens, which the GitHub Packages Maven registry does not accept — the symptom is an
> unexplained `401 Unauthorized` from `maven.pkg.github.com`.

**2. Add the server to `~/.m2/settings.xml`:**

```xml
<settings>
  <servers>
    <server>
      <id>github</id>
      <username>YOUR_GITHUB_USERNAME</username>
      <password>YOUR_GITHUB_TOKEN</password>
    </server>
  </servers>
</settings>
```

**3. Add the repository and the dependency to your project's `pom.xml`:**

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/DenissLarka/druvu-lib-fx</url>
    </repository>
</repositories>
```

```xml
<dependency>
    <groupId>com.druvu</groupId>
    <artifactId>druvu-lib-fx</artifactId>
    <version>2.3.0</version>
</dependency>
```

## Build

Requires **JDK 27 with JavaFX bundled** (e.g. Azul Zulu FX). JavaFX modules come from the JDK —
there are deliberately no `org.openjfx` dependencies, because druvu apps ship their own JDK via
the install pipeline.

```
mvn verify                                  # build + tests + quality gates
mvn -pl druvu-lib-fx-example javafx:run     # launch the Market Watch showcase
```

## License

[Apache-2.0](LICENSE). The `com.druvu.lib.fx.dock` package is vendored from DockFX under
MPL-2.0, with per-file headers kept — provenance and modifications in [NOTICE.md](NOTICE.md).

---

Part of [druvu](https://druvu.com) — modular Java libraries and JVM tooling, built to last.
