import android.app.UiAutomation;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;

/**
 * CI only: write the same XML as "uiautomator dump" without waiting for an idle screen.
 * Screens that redraw at least once a second (a blinking cursor, a ticking countdown)
 * never give uiautomator the one quiet second it waits for, so it writes nothing.
 * Runs with app_process on the throwaway emulator, using the classes in uiautomator.jar.
 */
public final class ShomerDump {
    public static void main(String[] args) throws Exception {
        if (args.length == 2 && "--decode".equals(args[0])) {
            // Synthetic fixture only: prove Android can decode the actual published bytes.
            android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(args[1]);
            if (bitmap == null || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
                throw new IllegalStateException("published image is not decodable");
            }
            System.out.println("decoded " + bitmap.getWidth() + "x" + bitmap.getHeight());
            bitmap.recycle();
            return;
        }
        Class<?> wrapper = Class.forName("com.android.uiautomator.core.UiAutomationShellWrapper");
        Object shell = wrapper.getDeclaredConstructor().newInstance();
        wrapper.getMethod("connect").invoke(shell);
        try {
            UiAutomation automation = (UiAutomation) wrapper.getMethod("getUiAutomation").invoke(shell);
            AccessibilityNodeInfo root = null;
            for (int i = 0; i < 20 && root == null; i++) {
                root = automation.getRootInActiveWindow();
                if (root == null) Thread.sleep(250);
            }
            if (root == null) throw new IllegalStateException("no active window");
            Class<?> dumper = Class.forName("com.android.uiautomator.core.AccessibilityNodeInfoDumper");
            dumper.getMethod("dumpWindowToFile", AccessibilityNodeInfo.class, File.class,
                    int.class, int.class, int.class)
                    .invoke(null, root, new File(args[0]), 0, Integer.parseInt(args[1]), Integer.parseInt(args[2]));
            System.out.println("dumped to: " + args[0]);
        } finally {
            wrapper.getMethod("disconnect").invoke(shell);
        }
    }
}
