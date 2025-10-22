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
import java.io.OutputStream;
import java.util.Set;
import java.util.UUID;

public class BluetoothHelper {
    private static final String TAG = "BluetoothHelper";
    private static final UUID MY_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"); // SPP UUID

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothSocket bluetoothSocket;
    private OutputStream outputStream;
    private Context context;
    private boolean isConnected = false;

    // Имя вашего ESP32 (измените на реальное имя вашего устройства)
    private static final String ESP32_NAME = "ESP32";

    public BluetoothHelper(Context context) {
        this.context = context;
        this.bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
    }

    /**
     * Проверка наличия Bluetooth на устройстве
     */
    public boolean isBluetoothAvailable() {
        return bluetoothAdapter != null;
    }

    /**
     * Проверка включен ли Bluetooth
     */
    public boolean isBluetoothEnabled() {
        return bluetoothAdapter != null && bluetoothAdapter.isEnabled();
    }

    /**
     * Проверка разрешений для Bluetooth
     */
    public boolean hasBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true; // Для старых версий Android разрешения не нужны
    }

    /**
     * Подключение к ESP32 (вызывать в фоновом потоке!)
     */
    public boolean connectToESP32() {
        if (!isBluetoothAvailable() || !isBluetoothEnabled()) {
            Log.e(TAG, "Bluetooth not available or not enabled");
            return false;
        }

        if (!hasBluetoothPermissions()) {
            Log.e(TAG, "Bluetooth permissions not granted");
            return false;
        }

        try {
            // Поиск ESP32 среди спаренных устройств
            BluetoothDevice esp32Device = findESP32Device();
            if (esp32Device == null) {
                Log.e(TAG, "ESP32 device not found in paired devices");
                return false;
            }

            // Создание сокета
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                        != PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }

            bluetoothSocket = esp32Device.createRfcommSocketToServiceRecord(MY_UUID);

            // Подключение
            bluetoothSocket.connect();
            outputStream = bluetoothSocket.getOutputStream();
            isConnected = true;

            Log.d(TAG, "Connected to ESP32 successfully");
            return true;

        } catch (IOException e) {
            Log.e(TAG, "Error connecting to ESP32: " + e.getMessage());
            disconnect();
            return false;
        }
    }

    /**
     * Поиск ESP32 устройства среди спаренных
     */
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

    /**
     * Отправка данных на ESP32 (вызывать в фоновом потоке!)
     */
    public void sendData(String data) {
        if (!isConnected || outputStream == null) {
            Log.w(TAG, "Not connected to ESP32");
            return;
        }

        new Thread(() -> {
            try {
                String message = data + "\n";
                outputStream.write(message.getBytes());
                outputStream.flush();
                Log.d(TAG, "Sent to ESP32: " + data);
            } catch (IOException e) {
                Log.e(TAG, "Error sending data: " + e.getMessage());
                isConnected = false;
            }
        }).start();
    }

    /**
     * Отключение от ESP32
     */
    public void disconnect() {
        try {
            if (outputStream != null) {
                outputStream.close();
                outputStream = null;
            }
            if (bluetoothSocket != null) {
                bluetoothSocket.close();
                bluetoothSocket = null;
            }
            isConnected = false;
            Log.d(TAG, "Disconnected from ESP32");
        } catch (IOException e) {
            Log.e(TAG, "Error disconnecting: " + e.getMessage());
        }
    }

    /**
     * Проверка подключения
     */
    public boolean isConnected() {
        return isConnected && bluetoothSocket != null && bluetoothSocket.isConnected();
    }
}