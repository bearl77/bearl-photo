package pl.bearl.photo.ui;

import java.util.concurrent.Callable;
import java.util.function.Consumer;
import pl.bearl.photo.app.port.BackgroundTasks;

/** Wykonuje „pracę w tle” od razu, w wątku testu. */
public final class ImmediateTasks implements BackgroundTasks {

    @Override
    public <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        T result;
        try {
            result = work.call();
        } catch (Exception e) {
            onError.accept(e);
            return;
        }
        onSuccess.accept(result);
    }

    @Override
    public void onUiThread(Runnable action) {
        action.run();
    }
}
