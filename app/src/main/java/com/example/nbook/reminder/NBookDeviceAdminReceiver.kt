package com.example.nbook.reminder

import android.app.admin.DeviceAdminReceiver

/** 设备管理员：仅申请 force-lock（强制锁屏）策略，供提醒到点锁屏；声明见 AndroidManifest + res/xml/device_admin.xml */
class NBookDeviceAdminReceiver : DeviceAdminReceiver()
