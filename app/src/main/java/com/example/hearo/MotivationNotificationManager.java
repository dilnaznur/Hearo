package com.example.hearo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import java.util.Random;

public class MotivationNotificationManager {
    public static void showMotivationNotification(Context context) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        String channelId = "motivation_channel";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    channelId,
                    "Daily Motivation",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            manager.createNotificationChannel(channel);
        }

        String[] messages = {
                "You are doing great! 💖",
                "You matter. You’re not alone. 🌈",
                "Your strength inspires others. Keep going! 💪",
                "Even silent voices are powerful. 🔇❤️",
                "You are seen. You are valued."
        };

        String message = messages[new Random().nextInt(messages.length)];

        Notification notification = new NotificationCompat.Builder(context, channelId)
                .setContentTitle("A little reminder 🌟")
                .setContentText(message)
                .setSmallIcon(R.drawable.heart)
                .setAutoCancel(true)
                .build();

        manager.notify(2, notification);
    }
}
