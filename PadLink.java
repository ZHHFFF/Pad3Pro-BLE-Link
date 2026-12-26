import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class PadLink extends BluetoothGattCallback {
    private static final UUID GAP = UUID.fromString("00001800-0000-1000-8000-00805f9b34fb");
    private static final UUID PPCP = UUID.fromString("00002a04-0000-1000-8000-00805f9b34fb");
    private static final int[] VERIFIED = {6, 6, 25, 500};
    private static final int MAX_INTERVAL = 9; // 11.25 ms in 1.25 ms units
    private static final int SKIP = 2;
    private static final int UNSUPPORTED = 3;
    private static final int RETRY = 75;
    private final CompletableFuture<Void> ready = new CompletableFuture<>();
    private final CompletableFuture<byte[]> preference = new CompletableFuture<>();
    private final CompletableFuture<Void> confirmed = new CompletableFuture<>();
    private volatile boolean disconnected;
    private volatile boolean matching;
    private volatile boolean requesting;

    @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
        if (status == 0 && state == BluetoothProfile.STATE_CONNECTED) {
            ready.complete(null);
        } else if (status != 0 || state == BluetoothProfile.STATE_DISCONNECTED) {
            disconnected = true;
            IOException error = new IOException("link closed");
            ready.completeExceptionally(error);
            preference.completeExceptionally(error);
            confirmed.completeExceptionally(error);
        }
    }

    @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
        BluetoothGattService gap = g.getService(GAP);
        BluetoothGattCharacteristic c = gap == null ? null : gap.getCharacteristic(PPCP);
        if (status != 0) {
            preference.completeExceptionally(new IOException("discovery failed"));
        } else if (c == null) {
            preference.complete(null);
        } else if (!g.readCharacteristic(c)) {
            preference.completeExceptionally(new IOException("read failed"));
        }
    }

    @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c,
                                                byte[] value, int status) {
        if (!PPCP.equals(c.getUuid())) return;
        if (status == 0) preference.complete(value);
        else preference.completeExceptionally(new IOException("read failed"));
    }

    // Hidden framework callback. A change notification is not a query of the initial interval.
    public void onConnectionUpdated(BluetoothGatt g, int interval, int latency, int timeout, int status) {
        if (status != 0) return;
        matching = interval >= VERIFIED[0] && interval <= MAX_INTERVAL
                && latency == VERIFIED[2] && timeout == VERIFIED[3];
        System.out.println("interval_ms=" + interval * 1.25 + " latency=" + latency
                + " supervision_ms=" + timeout * 10);
        if (requesting && matching) confirmed.complete(null);
    }

    static Context context() throws Exception {
        Looper.prepareMainLooper();
        Class<?> thread = Class.forName("android.app.ActivityThread");
        Object at = thread.getMethod("systemMain").invoke(null);
        Context c = (Context) thread.getMethod("getSystemContext").invoke(at);
        Class<?> manager = Class.forName("android.os.BluetoothServiceManager");
        try {
            Class.forName("android.bluetooth.BluetoothFrameworkInitializer")
                .getMethod("setBluetoothServiceManager", manager).invoke(null, manager.getConstructor().newInstance());
        } catch (InvocationTargetException e) {
            if (!(e.getCause() instanceof IllegalStateException)) throw e;
        }
        return c;
    }
    static BluetoothAdapter adapter(Context c) throws Exception {
        Class<?> type = Class.forName("android.bluetooth.IBluetoothManager");
        IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, "bluetooth_manager");
        Object m = Class.forName(type.getName()+"$Stub").getMethod("asInterface", IBinder.class).invoke(null,binder);
        Constructor<BluetoothAdapter> ctor = BluetoothAdapter.class.getDeclaredConstructor(type, Context.class);
        ctor.setAccessible(true);
        return ctor.newInstance(m,c);
    }
    private static boolean connected(BluetoothDevice d) throws ReflectiveOperationException {
        return d.getBondState() == BluetoothDevice.BOND_BONDED
                && KeyboardTarget.NAME.equals(d.getName())
                && (Boolean) BluetoothDevice.class.getMethod("isConnected").invoke(d);
    }

    private static boolean disabled() {
        return Files.exists(Path.of("disable")) || Files.exists(Path.of("remove"));
    }

    private static int result(int code, String text) {
        System.out.println(text);
        return code;
    }

    private int run(String action, String session) throws Exception {
        if (android.os.Process.myUid() != 0 || disabled()) return result(SKIP, "Inactive");
        KeyboardTarget target = KeyboardTarget.current(session);
        if (target == null) return result(SKIP, "No unique detached touchpad");
        String event = new BufferedReader(new InputStreamReader(System.in)).readLine();
        String pogo = KeyboardTarget.recentDetach(event, SystemClock.uptimeMillis() / 1000);
        if (pogo != null && !pogo.equals(target.address)) return result(SKIP, "Pogo and HID disagree");
        System.out.println(pogo == null ? "Target: unique live HID" : "Target: pogo detach + live HID");
        Context context = context();
        BluetoothDevice device = adapter(context).getRemoteDevice(pogo == null ? target.address : pogo);
        if (!connected(device)) return result(SKIP, "Pairing or connection not confirmed");

        BluetoothGatt gatt = device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE);
        if (gatt == null) return result(RETRY, "GATT unavailable");
        try {
            ready.get(6, TimeUnit.SECONDS);
            if (!gatt.discoverServices()) return result(RETRY, "Service discovery refused");
            byte[] bytes = preference.get(6, TimeUnit.SECONDS);
            if (bytes == null || bytes.length != 8) return result(UNSUPPORTED, "Missing or invalid PPCP");
            ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            int[] values = new int[4];
            for (int i = 0; i < values.length; i++) values[i] = Short.toUnsignedInt(buffer.getShort());
            if (!Arrays.equals(values, VERIFIED)) return result(UNSUPPORTED, "Unverified PPCP, skipped");
            System.out.println("PPCP " + Arrays.toString(values));
            if (action.equals("read")) return 0;

            // Allow Android's own parameter update to settle, then check for a dock or reconnect.
            Thread.sleep(2000);
            KeyboardTarget current = KeyboardTarget.current(session);
            if (disabled() || disconnected || current == null || !target.address.equals(current.address)
                    || !connected(device)) return result(SKIP, "Session changed");
            if (matching) return result(0, "Already at preferred parameters");
            requesting = true;
            boolean accepted = (Boolean) BluetoothGatt.class.getMethod("requestLeConnectionUpdate",
                    int.class, int.class, int.class, int.class, int.class, int.class)
                    .invoke(gatt, values[0], Math.max(values[1], MAX_INTERVAL), values[2], values[3], 0, 0);
            if (!accepted) return result(RETRY, "Request refused");
            confirmed.get(7, TimeUnit.SECONDS);
            if (disconnected || !matching) return result(RETRY, "Connection changed during update");
            return result(0, "Preferred parameters confirmed");
        } finally {
            gatt.close();
        }
    }

    public static void main(String[] args) {
        if (args.length != 2 || !(args[0].equals("apply") || args[0].equals("read"))) {
            System.exit(64);
        }
        int code;
        try {
            code = new PadLink().run(args[0], args[1]);
        } catch (IOException | TimeoutException | ExecutionException e) {
            code = result(RETRY, "Temporary failure: " + e.getClass().getSimpleName());
        } catch (Exception | LinkageError e) {
            // Platform exception messages and stack traces may contain device identifiers.
            code = result(UNSUPPORTED, "Platform error: " + e.getClass().getSimpleName());
        }
        System.exit(code);
    }
}
