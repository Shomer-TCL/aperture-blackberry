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
            // CI only: validate the original JPEG bounds, then decode an actual
            // sampled raster. Never allocate a full camera-sized bitmap in app_process.
            android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(args[1], bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                    !"image/jpeg".equals(bounds.outMimeType)) {
                System.err.println("Invalid published JPEG bounds: " + bounds.outWidth + "x" +
                        bounds.outHeight + " mime=" + bounds.outMimeType);
                System.exit(2);
            }
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inSampleSize = 1;
            while ((long) Math.max(bounds.outWidth, bounds.outHeight) >
                    512L * options.inSampleSize) {
                options.inSampleSize *= 2;
            }
            options.inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888;
            android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(args[1], options);
            if (bitmap == null || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
                System.err.println("Published JPEG bounds valid but sampled raster failed");
                System.exit(3);
            }
            // Pixel access also proves this is a decoded software raster, not just parsed headers.
            bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2);
            System.out.println("decoded " + bounds.outWidth + "x" + bounds.outHeight +
                    " sampled " + bitmap.getWidth() + "x" + bitmap.getHeight());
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
