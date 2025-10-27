package com.example.hearo;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import androidx.core.app.ActivityCompat;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Set;
import java.util.UUID;

public class BluetoothHelper {
    private static final String TAG = "BluetoothHelper";
    private static final UUID MY_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private static BluetoothHelper instance;

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothSocket bluetoothSocket;
    private OutputStream outputStream;
    private InputStream inputStream;
    private Context context;
    private boolean isConnected = false;
    private Thread connectionMonitorThread;
    private boolean shouldMonitor = false;

    private static final String ESP32_NAME = "ESP32";

    private BluetoothHelper(Context context) {
        this.context = context.getApplicationContext();
        this.bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
    }

    public static synchronized BluetoothHelper getInstance(Context context) {
        if (instance == null) {
            instance = new BluetoothHelper(context);
        }
        return instance;
    }

    public boolean isBluetoothAvailable() {
        return bluetoothAdapter != null;
    }

    public boolean isBluetoothEnabled() {
        return bluetoothAdapter != null && bluetoothAdapter.isEnabled();
    }

    public boolean hasBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public synchronized boolean connectToESP32() {
        if (!isBluetoothAvailable() || !isBluetoothEnabled()) {
            Log.e(TAG, "Bluetooth not available or not enabled");
            return false;
        }

        if (!hasBluetoothPermissions()) {
            Log.e(TAG, "Bluetooth permissions not granted");
            return false;
        }

        // ✅ КРИТИЧНО: Проверяем РЕАЛЬНОЕ состояние соединения
        if (isConnected && bluetoothSocket != null) {
            try {
                if (bluetoothSocket.isConnected()) {
                    Log.d(TAG, "Already connected to ESP32 - not reconnecting");
                    return true;
                }
            } catch (Exception e) {
                Log.w(TAG, "Socket check failed: " + e.getMessage());
                // Только теперь сбрасываем флаг
                isConnected = false;
            }
        }

        try {
            BluetoothDevice esp32Device = findESP32Device();
            if (esp32Device == null) {
                Log.e(TAG, "ESP32 device not found in paired devices");
                return false;
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                        != PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }

            Log.d(TAG, "Connecting to ESP32...");

            // ✅ Закрываем ТОЛЬКО если сокет НЕ подключен
            if (bluetoothSocket != null) {
                try {
                    if (!bluetoothSocket.isConnected()) {
                        bluetoothSocket.close();
                    } else {
                        // Уже подключен - не трогаем!
                        Log.d(TAG, "Socket already connected, keeping connection");
                        return true;
                    }
                } catch (IOException e) {
                    Log.w(TAG, "Error checking/closing socket: " + e.getMessage());
                }
            }

            bluetoothSocket = esp32Device.createRfcommSocketToServiceRecord(MY_UUID);
            bluetoothSocket.connect();

            outputStream = bluetoothSocket.getOutputStream();
            inputStream = bluetoothSocket.getInputStream();
            isConnected = true;

            Log.d(TAG, "✓ Connected to ESP32 successfully");
            startConnectionMonitor();

            return true;

        } catch (IOException e) {
            Log.e(TAG, "Error connecting to ESP32: " + e.getMessage());
            e.printStackTrace();
            disconnect();
            return false;
        }
    }

    private BluetoothDevice findESP32Device() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                return null;
            }
        }

        Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
        if (pairedDevices != null && !pairedDevices.isEmpty()) {
            for (BluetoothDevice device : pairedDevices) {
                String deviceName = device.getName();
                if (deviceName != null && deviceName.contains(ESP32_NAME)) {
                    Log.d(TAG, "Found ESP32: " + deviceName);
                    return device;
                }
            }
        }
        return null;
    }

    // Мониторинг соединения
    private void startConnectionMonitor() {
        stopConnectionMonitor();

        shouldMonitor = true;
        connectionMonitorThread = new Thread(() -> {
            while (shouldMonitor && isConnected) {
                try {
                    Thread.sleep(3000); // Проверка каждые 3 секунды

                    if (bluetoothSocket != null && !bluetoothSocket.isConnected()) {
                        Log.w(TAG, "Connection lost! Attempting to reconnect...");
                        isConnected = false;
                        reconnect();
                    }
                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    Log.e(TAG, "Monitor error: " + e.getMessage());
                }
            }
        });
        connectionMonitorThread.start();
    }

    private void stopConnectionMonitor() {
        shouldMonitor = false;
        if (connectionMonitorThread != null && connectionMonitorThread.isAlive()) {
            connectionMonitorThread.interrupt();
        }
    }

    // Переподключение
    private synchronized void reconnect() {
        Log.d(TAG, "Attempting reconnection...");
        disconnect();

        try {
            Thread.sleep(1000); // Ждём перед переподключением
            connectToESP32();
        } catch (InterruptedException e) {
            Log.e(TAG, "Reconnect interrupted");
        }
    }

    public void sendData(String data) {
        if (!isConnected) {
            Log.w(TAG, "Not connected to ESP32 - attempting to connect");
            connectToESP32();
            return;
        }

        if (outputStream == null) {
            Log.w(TAG, "OutputStream is null");
            return;
        }

        new Thread(() -> {
            synchronized (this) {
                try {
                    if (bluetoothSocket != null && bluetoothSocket.isConnected()) {
                        String message = data + "\n";
                        outputStream.write(message.getBytes());
                        outputStream.flush();
                        Log.d(TAG, "✓ Sent to ESP32: " + data);
                    } else {
                        Log.e(TAG, "Socket not connected, reconnecting...");
                        isConnected = false;
                        reconnect();
                    }
                } catch (IOException e) {
                    Log.e(TAG, "Error sending data: " + e.getMessage());
                    isConnected = false;
                    reconnect();
                }
            }
        }).start();
    }

    public synchronized void disconnect() {
        shouldMonitor = false;

        try {
            if (inputStream != null) {
                inputStream.close();
                inputStream = null;
            }
        } catch (IOException e) {
            Log.e(TAG, "Error closing input stream: " + e.getMessage());
        }

        try {
            if (outputStream != null) {
                outputStream.close();
                outputStream = null;
            }
        } catch (IOException e) {
            Log.e(TAG, "Error closing output stream: " + e.getMessage());
        }

        try {
            if (bluetoothSocket != null) {
                bluetoothSocket.close();
                bluetoothSocket = null;
            }
        } catch (IOException e) {
            Log.e(TAG, "Error closing socket: " + e.getMessage());
        }

        isConnected = false;
        Log.d(TAG, "Disconnected from ESP32");
    }

    public boolean isConnected() {
        if (!isConnected) return false;

        try {
            return bluetoothSocket != null && bluetoothSocket.isConnected();
        } catch (Exception e) {
            isConnected = false;
            return false;
        }
    }

    // Принудительное переподключение
    public synchronized boolean forceReconnect() {
        Log.d(TAG, "Force reconnect requested");
        disconnect();
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
        return connectToESP32();
    }
}