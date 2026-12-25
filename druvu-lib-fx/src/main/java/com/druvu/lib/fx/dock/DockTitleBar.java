/**
 * @file DockTitleBar.java
 * @brief Class implementing a generic base for a dock node title bar.
 *
 * @section License
 *          This Source Code Form is subject to the terms of the Mozilla Public
 *          License, v. 2.0. If a copy of the MPL was not distributed with this
 *          file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Adopted into druvu-lib-fx from DockFX (https://github.com/RobertBColton/DockFX), MPL-2.0.
 * Changes: repackaged org.dockfx -> com.druvu.lib.fx.dock; the title-bar drag now honours
 * DockNode.isFloatable() so setFloatable(false) truly pins a node (upstream ignored it, letting a
 * non-closable node be dragged out with no way back). See NOTICE.md.
 **/

package com.druvu.lib.fx.dock;

import java.util.HashMap;
import java.util.List;

import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;

/**
 * Base class for a dock node title bar that provides the mouse dragging functionality, captioning,
 * docking, and state manipulation.
 * 
 * @since DockFX 0.1
 */
public class DockTitleBar extends HBox implements EventHandler<MouseEvent> {

  /**
   * The DockNode this node is a title bar for.
   */
  private DockNode dockNode;
  /**
   * The label node used for captioning and the graphic.
   */
  private Label label;
  /**
   * State manipulation buttons including close, maximize, detach, and restore.
   */
  private Button closeButton, stateButton;

  /**
   * Creates a default DockTitleBar with captions and dragging behavior.
   * 
   * @param dockNode The docking node that requires a title bar.
   */
  public DockTitleBar(DockNode dockNode) {
    this.dockNode = dockNode;

    label = new Label("Dock Title Bar");
    label.textProperty().bind(dockNode.titleProperty());
    label.graphicProperty().bind(dockNode.graphicProperty());

    stateButton = new Button();
    stateButton.setOnAction(new EventHandler<ActionEvent>() {
      @Override
      public void handle(ActionEvent event) {
        if (dockNode.isFloating()) {
          dockNode.setMaximized(!dockNode.isMaximized());
        } else if (dockNode.isFloatable()) {
          dockNode.setFloating(true);
        }
      }
    });
    // druvu: a pinned node has nothing to press here; a floating one still maximizes with it.
    stateButton.visibleProperty().bind(dockNode.floatableProperty().or(dockNode.floatingProperty()));

    closeButton = new Button();
    closeButton.setOnAction(new EventHandler<ActionEvent>() {
      @Override
      public void handle(ActionEvent event) {
        dockNode.close();
      }
    });
    closeButton.visibleProperty().bind(dockNode.closableProperty());

    // create a pane that will stretch to make the buttons right aligned
    Pane fillPane = new Pane();
    HBox.setHgrow(fillPane, Priority.ALWAYS);

    getChildren().addAll(label, fillPane, stateButton, closeButton);

    this.addEventHandler(MouseEvent.MOUSE_PRESSED, this);
    this.addEventHandler(MouseEvent.DRAG_DETECTED, this);
    this.addEventHandler(MouseEvent.MOUSE_DRAGGED, this);
    this.addEventHandler(MouseEvent.MOUSE_RELEASED, this);

    label.getStyleClass().add("dock-title-label");
    closeButton.getStyleClass().add("dock-close-button");
    stateButton.getStyleClass().add("dock-state-button");
    this.getStyleClass().add("dock-title-bar");
  }

  /**
   * Whether this title bar is currently being dragged.
   *
   * @return Whether this title bar is currently being dragged.
   */
  public final boolean isDragging() {
    return dragging;
  }

  /**
   * The label used for captioning and to provide a graphic.
   *
   * @return The label used for captioning and to provide a graphic.
   */
  public final Label getLabel() {
    return label;
  }

  /**
   * The button used for closing this title bar and its associated dock node.
   *
   * @return The button used for closing this title bar and its associated dock node.
   */
  public final Button getCloseButton() {
    return closeButton;
  }

  /**
   * The button used for detaching, maximizing, or restoring this title bar and its associated dock
   * node.
   *
   * @return The button used for detaching, maximizing, or restoring this title bar and its
   *         associated dock node.
   */
  public final Button getStateButton() {
    return stateButton;
  }

  /**
   * The dock node that is associated with this title bar.
   *
   * @return The dock node that is associated with this title bar.
   */
  public final DockNode getDockNode() {
    return dockNode;
  }

  /**
   * The mouse location of the original click which we can use to determine the offset during drag.
   * Title bar dragging is asynchronous so it will not be negatively impacted by less frequent or
   * lagging mouse events as in the case of most current JavaFX implementations on Linux.
   */
  private Point2D dragStart;
  /**
   * Whether this title bar is currently being dragged.
   */
  private boolean dragging = false;
  /**
   * The current node being dragged over for each pane so we can keep track of enter/exit events.
   */
  private HashMap<DockPane, Node> dragNodes = new HashMap<DockPane, Node>();
  /**
   * The pane this node was dragged out of, which passes the mouse on until the button is released.
   */
  private DockPane leftPane;

  /**
   * The task that is to be executed when the dock event target is picked. This provides context for
   * what specific events and what order the events should be fired.
   * 
   * @since DockFX 0.1
   */
  private interface EventTask {
    /**
     * Fires the task's events.
     * 
     * @param dockPane The pane the node is in.
     * @param node The node that was chosen as the event target.
     * @param dragNode The node that was last event target.
     */
    void run(DockPane dockPane, Node node, Node dragNode);
  }

  /**
   * Pick an event target for a dock event based on the location: the deepest node at that point in
   * the dock pane in front there, if there is one. Run the event task with the target and the
   * previous target of the last dock event if one is cached. Every other pane the drag was over is
   * told that it left (druvu: upstream searched every window from its root, so two windows on top
   * of each other both took the panel, and a background or a hidden page under the pane took the
   * events in its place).
   * 
   * @param location The location of the dock event in screen coordinates.
   * @param eventTask The event task to be run when the event target is found.
   * @param explicit The event to be fired on the previous target of a pane the drag has left.
   */
  private void pickEventTarget(Point2D location, EventTask eventTask, Event explicit) {
    DockPane front = DockPane.frontPaneAt(location, this.dockNode.getStage());

    // a copy: a drop closes the floating stage, and a pane inside that one leaves the list
    for (DockPane dockPane : List.copyOf(DockPane.dockPanes)) {
      Node dragNode = dragNodes.get(dockPane);
      if (dockPane != front && dragNode != null) {
        Event.fireEvent(dragNode, explicit.copyFor(this, dragNode));
        dragNodes.remove(dockPane);
      }
    }
    if (front != null) {
      eventTask.run(front, deepestNodeAt(front, location), dragNodes.get(front));
    }
  }

  private static Node deepestNodeAt(Parent parent, Point2D location) {
    for (Node node : parent.getChildrenUnmodifiable()) {
      if (node.isVisible() && !node.isMouseTransparent()
          && node.contains(node.screenToLocal(location))) {
        return node instanceof Parent child ? deepestNodeAt(child, location) : node;
      }
    }
    return parent;
  }

  @Override
  public void handle(MouseEvent event) {
    if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
      if (dockNode.isFloating() && event.getClickCount() == 2
          && event.getButton() == MouseButton.PRIMARY) {
        dockNode.setMaximized(!dockNode.isMaximized());
      } else {
        // drag detected is used in place of mouse pressed so there is some threshold for the
        // dragging which is determined by the default drag detection threshold
        dragStart = new Point2D(event.getX(), event.getY());
      }
    } else if (event.getEventType() == MouseEvent.DRAG_DETECTED) {
      if (!dockNode.isFloating()) {
        // A pinned (non-floatable) node must not pop out on a title-bar drag: upstream ignored
        // isFloatable() here, so setFloatable(false) had no effect against dragging and a
        // non-closable pinned node could be detached with no way to re-dock it. Swallow the drag.
        if (!dockNode.isFloatable()) {
          return;
        }
        // if we are not using a custom title bar and the user
        // is not forcing the default one for floating and
        // the dock node does have native window decorations
        // then we need to offset the stage position by
        // the height of this title bar
        if (!dockNode.isCustomTitleBar() && dockNode.isDecorated()) {
          dockNode.setFloating(true, new Point2D(0, DockTitleBar.this.getHeight()));
        } else {
          dockNode.setFloating(true);
        }

        // TODO: Find a better solution.
        // Temporary work around for nodes losing the drag event when removed from
        // the scene graph.
        // A possible alternative is to use "ghost" panes in the DockPane layout
        // while making DockNode simply an overlay stage that is always shown.
        // However since flickering when popping out was already eliminated that would
        // be overkill and is not a suitable solution for native decorations.
        // Bug report open: https://bugs.openjdk.java.net/browse/JDK-8133335
        leftPane = this.getDockNode().getDockPane();
        if (leftPane != null) {
          leftPane.addEventFilter(MouseEvent.MOUSE_DRAGGED, this);
          leftPane.addEventFilter(MouseEvent.MOUSE_RELEASED, this);
        }
      } else if (dockNode.isMaximized()) {
        double ratioX = event.getX() / this.getDockNode().getWidth();
        double ratioY = event.getY() / this.getDockNode().getHeight();

        // Please note that setMaximized is ruined by width and height changes occurring on the
        // stage and there is currently a bug report filed for this though I did not give them an
        // accurate test case which I should and wish I would have. This was causing issues in the
        // original release requiring maximized behavior to be implemented manually by saving the
        // restored bounds. The problem was that the resize functionality in DockNode.java was
        // executing at the same time canceling the maximized change.
        // https://bugs.openjdk.java.net/browse/JDK-8133334

        // restore/minimize the window after we have obtained its dimensions
        dockNode.setMaximized(false);

        // scale the drag start location by our restored dimensions
        dragStart = new Point2D(ratioX * dockNode.getWidth(), ratioY * dockNode.getHeight());
      }
      dragging = true;
      event.consume();
    } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED) {
      if (dockNode.isFloating() && event.getClickCount() == 2
          && event.getButton() == MouseButton.PRIMARY) {
        event.setDragDetect(false);
        event.consume();
        return;
      }

      if (!dragging)
        return;

      Stage stage = dockNode.getStage();
      Insets insetsDelta = this.getDockNode().getBorderPane().getInsets();

      // dragging this way makes the interface more responsive in the event
      // the system is lagging as is the case with most current JavaFX
      // implementations on Linux
      stage.setX(event.getScreenX() - dragStart.getX() - insetsDelta.getLeft());
      stage.setY(event.getScreenY() - dragStart.getY() - insetsDelta.getTop());

      // TODO: change the pick result by adding a copyForPick()
      DockEvent dockEnterEvent =
          new DockEvent(this, DockEvent.NULL_SOURCE_TARGET, DockEvent.DOCK_ENTER, event.getX(),
              event.getY(), event.getScreenX(), event.getScreenY(), null);
      DockEvent dockOverEvent =
          new DockEvent(this, DockEvent.NULL_SOURCE_TARGET, DockEvent.DOCK_OVER, event.getX(),
              event.getY(), event.getScreenX(), event.getScreenY(), null);
      DockEvent dockExitEvent =
          new DockEvent(this, DockEvent.NULL_SOURCE_TARGET, DockEvent.DOCK_EXIT, event.getX(),
              event.getY(), event.getScreenX(), event.getScreenY(), null);

      EventTask eventTask = new EventTask() {
        @Override
        public void run(DockPane dockPane, Node node, Node dragNode) {
          if (dragNode != node) {
            Event.fireEvent(node, dockEnterEvent.copyFor(DockTitleBar.this, node));

            if (dragNode != null) {
              // fire the dock exit first so listeners
              // can actually keep track of the node we
              // are currently over and know when we
              // aren't over any which DOCK_OVER
              // does not provide
              Event.fireEvent(dragNode, dockExitEvent.copyFor(DockTitleBar.this, dragNode));
            }

            dragNodes.put(dockPane, node);
          }
          Event.fireEvent(node, dockOverEvent.copyFor(DockTitleBar.this, node));
        }
      };

      this.pickEventTarget(new Point2D(event.getScreenX(), event.getScreenY()), eventTask,
          dockExitEvent);
    } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED) {
      if (!dragging) {
        // druvu: a click on the title bar is no drop
        return;
      }
      dragging = false;

      DockEvent dockReleasedEvent =
          new DockEvent(this, DockEvent.NULL_SOURCE_TARGET, DockEvent.DOCK_RELEASED, event.getX(),
              event.getY(), event.getScreenX(), event.getScreenY(), null, this.getDockNode());

      EventTask eventTask = new EventTask() {
        @Override
        public void run(DockPane dockPane, Node node, Node dragNode) {
          Event.fireEvent(node, dockReleasedEvent.copyFor(DockTitleBar.this, node));
        }
      };

      DockEvent dockExitEvent =
          new DockEvent(this, DockEvent.NULL_SOURCE_TARGET, DockEvent.DOCK_EXIT, event.getX(),
              event.getY(), event.getScreenX(), event.getScreenY(), null);

      this.pickEventTarget(new Point2D(event.getScreenX(), event.getScreenY()), eventTask,
          dockExitEvent);

      dragNodes.clear();

      // Remove temporary event handler for bug mentioned above. (druvu: from the pane that got it;
      // the node is in the pane it was dropped on by now, and upstream took it off that one.)
      if (leftPane != null) {
        leftPane.removeEventFilter(MouseEvent.MOUSE_DRAGGED, this);
        leftPane.removeEventFilter(MouseEvent.MOUSE_RELEASED, this);
        leftPane = null;
      }
    }
  }
}
