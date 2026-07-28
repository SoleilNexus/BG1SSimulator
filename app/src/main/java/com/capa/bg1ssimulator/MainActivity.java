package com.capa.bg1ssimulator;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattServer;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "BG1SSimulator";
    private static final int REQUEST_PERMISSIONS = 1;
    private static final int REQUEST_ENABLE_BLUETOOTH = 2;

    private BluetoothManager bluetoothManager;
    private BluetoothAdapter bluetoothAdapter;
    private BluetoothGattServer gattServer;
    private BluetoothLeAdvertiser advertiser;

    private TextView tvStatus;
    private Button btnStart, btnSimulate;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // 連線狀態
    private enum State { IDLE, WAIT_FA, HANDSHAKING, READY }
    private State state = State.IDLE;
    private BluetoothDevice connectedDevice;

    // 握手用變量
    private byte[] r1FromApp, r2Device, randDevice, kaKey;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        btnStart = findViewById(R.id.btnStartServer);
        btnSimulate = findViewById(R.id.btnSimulateMeasure);

        // 初始化藍牙管理器
        bluetoothManager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        bluetoothAdapter = bluetoothManager.getAdapter();

        btnStart.setOnClickListener(v -> checkPermissionsAndStart());
        btnSimulate.setOnClickListener(v -> simulateMeasurement());
    }

    // ================== 權限檢查輔助方法 ==================

    private boolean hasBluetoothConnectPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private boolean hasBluetoothAdvertisePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void checkPermissionsAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!hasBluetoothConnectPermission() || !hasBluetoothAdvertisePermission()) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE},
                        REQUEST_PERMISSIONS);
                return;
            }
        }
        startServerAndAdvertising();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startServerAndAdvertising();
            } else {
                Toast.makeText(this, "必須授予藍牙權限", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ENABLE_BLUETOOTH) {
            if (resultCode == RESULT_OK) {
                // 用戶開啟了藍牙，重新啟動
                startServerAndAdvertising();
            } else {
                Toast.makeText(this, "必須開啟藍牙才能使用", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ================== 啟動伺服器與廣播 ==================

    private void startServerAndAdvertising() {
        // 檢查藍牙是否可用
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "此裝置不支援藍牙", Toast.LENGTH_LONG).show();
            return;
        }

        // 檢查藍牙是否已開啟
        if (!bluetoothAdapter.isEnabled()) {
            Toast.makeText(this, "請先開啟藍牙", Toast.LENGTH_LONG).show();
            Intent enableBtIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            startActivityForResult(enableBtIntent, REQUEST_ENABLE_BLUETOOTH);
            return;
        }

        // 檢查是否支援 BLE 外設模式
        if (!bluetoothAdapter.isMultipleAdvertisementSupported()) {
            Toast.makeText(this, "此裝置不支援 BLE 廣播", Toast.LENGTH_LONG).show();
            return;
        }

        if (!hasBluetoothConnectPermission() || !hasBluetoothAdvertisePermission()) {
            checkPermissionsAndStart();
            return;
        }

        // 建立 GATT 伺服器
        gattServer = bluetoothManager.openGattServer(this, gattServerCallback);
        setupServices();

        // 設定裝置名稱
        bluetoothAdapter.setName("BG1S 11070");

        // 開始廣播
        advertiser = bluetoothAdapter.getBluetoothLeAdvertiser();
        AdvertiseSettings settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .setConnectable(true)
                .build();

        AdvertiseData data = new AdvertiseData.Builder()
                .setIncludeDeviceName(true)
                .addServiceUuid(new ParcelUuid(BleUuid.SERVICE_BG1S))
                .build();

        advertiser.startAdvertising(settings, data, new AdvertiseCallback() {
            @Override
            public void onStartSuccess(AdvertiseSettings settingsInEffect) {
                Log.d(TAG, "廣播已啟動");
                runOnUiThread(() -> {
                    tvStatus.setText("狀態：廣播中，等待連接...");
                    btnStart.setEnabled(false);
                });
            }

            @Override
            public void onStartFailure(int errorCode) {
                Log.e(TAG, "廣播啟動失敗: " + errorCode);
                runOnUiThread(() -> tvStatus.setText("廣播失敗，錯誤代碼：" + errorCode));
            }
        });
    }

    private void setupServices() {
        if (!hasBluetoothConnectPermission()) return;

        // 主服務 BG1S
        BluetoothGattService bg1sService = new BluetoothGattService(
                BleUuid.SERVICE_BG1S, BluetoothGattService.SERVICE_TYPE_PRIMARY);

        // TX 特徵：Write
        BluetoothGattCharacteristic txChar = new BluetoothGattCharacteristic(
                BleUuid.CHAR_TX,
                BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_WRITE);
        bg1sService.addCharacteristic(txChar);

        // RX 特徵：Notify
        BluetoothGattCharacteristic rxChar = new BluetoothGattCharacteristic(
                BleUuid.CHAR_RX,
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                0);
        rxChar.addDescriptor(new BluetoothGattDescriptor(
                BleUuid.CLIENT_CONFIG,
                BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE));
        bg1sService.addCharacteristic(rxChar);

        // 設備資訊服務 (0x180A)
        BluetoothGattService devInfoService = new BluetoothGattService(
                BleUuid.SERVICE_DEVINFO, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        devInfoService.addCharacteristic(createReadOnlyChar(BleUuid.CHAR_MODEL, "BG1S 11070"));
        devInfoService.addCharacteristic(createReadOnlyChar(BleUuid.CHAR_SERIAL, "1234567890"));
        devInfoService.addCharacteristic(createReadOnlyChar(BleUuid.CHAR_FW_REV, "1.0.0"));
        devInfoService.addCharacteristic(createReadOnlyChar(BleUuid.CHAR_HW_REV, "1.0.0"));
        devInfoService.addCharacteristic(createReadOnlyChar(BleUuid.CHAR_MANUF, "iHealth Labs"));

        gattServer.addService(bg1sService);
        gattServer.addService(devInfoService);
    }

    private BluetoothGattCharacteristic createReadOnlyChar(UUID uuid, String value) {
        BluetoothGattCharacteristic c = new BluetoothGattCharacteristic(
                uuid,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ);
        c.setValue(value);
        return c;
    }

    // ================== GATT 伺服器回調 ==================

    private final BluetoothGattServerCallback gattServerCallback = new BluetoothGattServerCallback() {
        @Override
        public void onConnectionStateChange(BluetoothDevice device, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                connectedDevice = device;
                state = State.WAIT_FA;
                Log.d(TAG, "設備已連接：" + device.getAddress());
                runOnUiThread(() -> {
                    tvStatus.setText("已連接：" + device.getAddress());
                    btnSimulate.setEnabled(false);
                });
                // 稍後發送 0xFD 連接確認
                handler.postDelayed(() -> sendNotification(0xFD, null), 300);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connectedDevice = null;
                state = State.IDLE;
                Log.d(TAG, "設備已斷開");
                runOnUiThread(() -> {
                    tvStatus.setText("廣播中，等待連接...");
                    btnSimulate.setEnabled(false);
                });
            }
        }

        @Override
        public void onCharacteristicWriteRequest(BluetoothDevice device, int requestId,
                                                 BluetoothGattCharacteristic characteristic,
                                                 boolean preparedWrite, boolean responseNeeded,
                                                 int offset, byte[] value) {
            if (BleUuid.CHAR_TX.equals(characteristic.getUuid())) {
                FrameHelper.ParsedFrame frame = FrameHelper.parseFrame(value);
                if (frame != null) {
                    Log.d(TAG, "收到命令: 0x" + Integer.toHexString(frame.cmd));
                    if (responseNeeded && hasBluetoothConnectPermission()) {
                        gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null);
                    }
                    processCommand(device, frame.cmd, frame.payload);
                } else {
                    if (responseNeeded && hasBluetoothConnectPermission()) {
                        gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, offset, null);
                    }
                }
            }
        }

        @Override
        public void onCharacteristicReadRequest(BluetoothDevice device, int requestId,
                                                int offset, BluetoothGattCharacteristic characteristic) {
            super.onCharacteristicReadRequest(device, requestId, offset, characteristic);
        }
    };

    // ================== 命令處理 ==================

    private void processCommand(BluetoothDevice device, int cmd, byte[] payload) {
        switch (state) {
            case WAIT_FA:
                if (cmd == 0xFA && payload.length >= 16) {
                    handleHandshakeFa(payload);
                }
                break;
            case HANDSHAKING:
                if (cmd == 0xFC && payload.length == 16) {
                    handleHandshakeFc(payload);
                }
                break;
            case READY:
                handleBusinessCommand(cmd, payload);
                break;
        }
    }

    private void handleHandshakeFa(byte[] r1) {
        r1FromApp = r1;
        r2Device = new byte[16];
        randDevice = new byte[16];
        new SecureRandom().nextBytes(r2Device);
        new SecureRandom().nextBytes(randDevice);

        byte[] fixedKey = XXTEA.fixedKey();
        kaKey = XXTEA.encrypt(r2Device, fixedKey);
        if (kaKey == null) {
            disconnect();
            return;
        }

        // 填充 R1 至 20 字節並加密
        byte[] r1Padded = new byte[20];
        System.arraycopy(r1, 0, r1Padded, 0, 16);
        byte[] r1Enc = XXTEA.encrypt(r1Padded, kaKey);
        if (r1Enc == null) {
            disconnect();
            return;
        }

        // 組裝 0xFB
        byte[] fbPayload = new byte[52];
        System.arraycopy(r2Device, 0, fbPayload, 0, 16);
        System.arraycopy(r1Enc, 0, fbPayload, 16, 20);
        System.arraycopy(randDevice, 0, fbPayload, 36, 16);

        sendNotification(0xFB, fbPayload);
        state = State.HANDSHAKING;
        runOnUiThread(() -> tvStatus.setText("握手中..."));
    }

    private void handleHandshakeFc(byte[] encR2) {
        byte[] decrypted = XXTEA.decrypt(encR2, kaKey);
        if (decrypted != null && Arrays.equals(decrypted, r2Device)) {
            state = State.READY;
            Log.d(TAG, "握手成功");
            runOnUiThread(() -> {
                tvStatus.setText("握手完成，可模擬測量");
                btnSimulate.setEnabled(true);
            });
            sendNotification(0xFD, null);
        } else {
            Log.e(TAG, "握手失敗");
            disconnect();
        }
    }

    private void handleBusinessCommand(int cmd, byte[] payload) {
        switch (cmd) {
            case 0xA0: // 查詢設備狀態
                byte[] status = new byte[]{ (byte) 90, 0x01, 0x01 };
                sendNotification(0xA0, status);
                break;
            case 0xA1:
                sendNotification(0xA1, new byte[]{0x00});
                break;
        }
    }

    // ================== 發送通知 ==================

    private void sendNotification(int cmd, byte[] payload) {
        if (connectedDevice == null || gattServer == null) return;
        if (!hasBluetoothConnectPermission()) return;

        BluetoothGattCharacteristic rxChar = gattServer.getService(BleUuid.SERVICE_BG1S)
                .getCharacteristic(BleUuid.CHAR_RX);
        byte[] frame = FrameHelper.buildFrame(cmd, payload);
        rxChar.setValue(frame);
        gattServer.notifyCharacteristicChanged(connectedDevice, rxChar, false);
    }

    private void disconnect() {
        if (connectedDevice != null && hasBluetoothConnectPermission()) {
            gattServer.cancelConnection(connectedDevice);
        }
    }

    // ================== 模擬測量 ==================

    private void simulateMeasurement() {
        if (state != State.READY || connectedDevice == null) {
            Toast.makeText(this, "尚未完成握手", Toast.LENGTH_SHORT).show();
            return;
        }
        // 試紙插入
        sendNotification(0xA4, new byte[]{0x01});
        handler.postDelayed(() -> {
            // 校碼成功
            sendNotification(0xA4, new byte[]{0x00});
            // 吸血
            sendNotification(0xA3, null);
            // 測量結果：114 mg/dL -> 大端序 0x00 0x72
            handler.postDelayed(() -> {
                sendNotification(0xA5, new byte[]{0x00, 0x00, (byte) 0x72});
                // 拔片
                handler.postDelayed(() -> sendNotification(0xA4, new byte[]{0x02}), 500);
            }, 800);
        }, 500);
        tvStatus.setText("模擬測量中...");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (gattServer != null && hasBluetoothConnectPermission()) {
            gattServer.close();
        }
        if (advertiser != null && hasBluetoothAdvertisePermission()) {
            advertiser.stopAdvertising(null);
        }
    }
}