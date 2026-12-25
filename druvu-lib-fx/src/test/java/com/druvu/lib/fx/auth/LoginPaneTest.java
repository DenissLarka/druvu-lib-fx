package com.druvu.lib.fx.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.FxTestToolkit;
import com.druvu.lib.fx.exec.FxExec;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

public class LoginPaneTest {

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void successInvokesOnSuccessWithPrincipalOffThenBackOnFx() throws InterruptedException {
        try (FxExec exec = new FxExec()) {
            final AtomicReference<String> principal = new AtomicReference<>();
            final AtomicBoolean onFxThread = new AtomicBoolean(false);
            final CountDownLatch done = new CountDownLatch(1);

            final Authenticator<String> auth = (user, pass) -> {
                // runs off the FX thread
                if ("neo".equals(user) && "matrix".equals(new String(pass))) {
                    return "principal:" + user;
                }
                throw new IllegalArgumentException("Invalid username or password");
            };

            Platform.runLater(() -> {
                final LoginPane<String> pane = new LoginPane<>(exec, auth, p -> {
                    onFxThread.set(Platform.isFxApplicationThread());
                    principal.set(p);
                    done.countDown();
                });
                pane.submit("neo", "matrix".toCharArray());
            });

            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(principal.get()).isEqualTo("principal:neo");
            assertThat(onFxThread.get()).isTrue();
        }
    }

    @Test
    public void rejectionDoesNotCallOnSuccessAndClearsBusy() throws InterruptedException {
        try (FxExec exec = new FxExec()) {
            final AtomicBoolean succeeded = new AtomicBoolean(false);
            final AtomicReference<LoginPane<String>> ref = new AtomicReference<>();
            final CountDownLatch built = new CountDownLatch(1);

            final Authenticator<String> auth = (user, pass) -> {
                throw new IllegalStateException("nope");
            };

            Platform.runLater(() -> {
                final LoginPane<String> pane = new LoginPane<>(exec, auth, p -> succeeded.set(true));
                ref.set(pane);
                pane.submit("who", "ever".toCharArray());
                built.countDown();
            });
            assertThat(built.await(10, TimeUnit.SECONDS)).isTrue();

            // Poll until the async rejection has settled (busy back to false), then verify.
            final CountDownLatch settled = new CountDownLatch(1);
            pollBusyCleared(ref, settled);
            assertThat(settled.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(succeeded.get()).isFalse();
        }
    }

    private void pollBusyCleared(AtomicReference<LoginPane<String>> ref, CountDownLatch settled) {
        Platform.runLater(() -> {
            if (ref.get() != null && !ref.get().busyProperty().get()) {
                settled.countDown();
            } else {
                pollBusyCleared(ref, settled);
            }
        });
    }

    /** The caller may wipe its password as soon as submit returns; the authenticator then found the wiped one. */
    @Test
    public void theAuthenticatorGetsItsOwnCopyOfThePassword() throws Exception {
        try (FxExec exec = new FxExec()) {
            final CountDownLatch wiped = new CountDownLatch(1);
            final CompletableFuture<String> seen = new CompletableFuture<>();
            final Authenticator<String> auth = (user, pass) -> {
                wiped.await();
                seen.complete(new String(pass));
                return user;
            };
            FxTestToolkit.runOnFx(() -> {
                final char[] password = "matrix".toCharArray();
                new LoginPane<>(exec, auth, principal -> {}).submit("neo", password);
                Arrays.fill(password, '0');
                wiped.countDown();
            });
            assertThat(seen.get(10, TimeUnit.SECONDS)).isEqualTo("matrix");
        }
    }

    /** The button is off without a username, and Enter in a field has to be too. */
    @Test
    public void enterWithoutAUsernameDoesNotSignIn() throws InterruptedException {
        try (FxExec exec = new FxExec()) {
            FxTestToolkit.runOnFx(() -> {
                final LoginPane<String> pane = new LoginPane<>(exec, (user, pass) -> user, principal -> {});
                final Pane form = (Pane) pane.getChildren().getFirst();
                form.getChildren().stream()
                        .filter(TextField.class::isInstance)
                        .forEach(field -> field.fireEvent(new ActionEvent()));
                assertThat(pane.busyProperty().get()).as("signing in").isFalse();
            });
        }
    }

    /** The app's next screen failing to build left the login screen standing, with nothing said or logged. */
    @Test
    public void aFailureInTheAppsCallbackIsNotSwallowed() throws Exception {
        final CompletableFuture<Throwable> uncaught = new CompletableFuture<>();
        final IllegalStateException failure = new IllegalStateException("the workspace does not open");
        FxTestToolkit.runOnFx(() ->
                Thread.currentThread().setUncaughtExceptionHandler((thread, thrown) -> uncaught.complete(thrown)));
        try (FxExec exec = new FxExec()) {
            FxTestToolkit.runOnFx(() -> new LoginPane<>(exec, (user, pass) -> user, principal -> {
                        throw failure;
                    })
                    .submit("neo", new char[0]));
            assertThat(uncaught.get(3, TimeUnit.SECONDS)).isSameAs(failure);
        } finally {
            FxTestToolkit.runOnFx(() -> Thread.currentThread().setUncaughtExceptionHandler(null));
        }
    }
}
