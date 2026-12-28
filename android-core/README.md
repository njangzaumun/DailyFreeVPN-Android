# DailyFreeVPN Android connection code

**Android 2.9.1** · [Download the app](../downloads/) · [Package checksums](../downloads/SHA256SUMS)

မြန်မာ · ဒီဖိုင်တွဲမှာ VPN ချိတ်ဆက်ပုံ၊ ဖုန်းထဲမှာ VPN Key သိမ်းပုံနဲ့ Wi-Fi ကနေ မိုဘိုင်းဒေတာ ပြောင်းချိန်မှာ ချိတ်ဆက်မှုကို ပြန်စစ်ပုံ လေ့လာနိုင်ပါတယ်။ App တစ်ခုလုံး တည်ဆောက်ဖို့ လိုတဲ့ ဖိုင်အားလုံး မပါဝင်ပါဘူး။ ဖုန်းမှာသုံးဖို့ [Universal APK](https://github.com/njangzaumun/DailyFreeVPN-Android/raw/refs/heads/main/downloads/DailyFreeVPN-Universal.apk) ကို ဒေါင်းပါ။

中文 · 本目录公开 Android 端的部分连接代码和测试，包括配置解析、本地密钥存储和网络切换。这些文件无法单独构建完整的应用。如需安装，请下载[通用版 APK](https://github.com/njangzaumun/DailyFreeVPN-Android/raw/refs/heads/main/downloads/DailyFreeVPN-Universal.apk)。

## What you can inspect

This snapshot follows a connection from a user-supplied profile to the Android tunnel. The app interface, accounts, checkout, service backend and desktop implementations are maintained separately. These files alone cannot build the complete APK.

| Step | Implementation |
| --- | --- |
| Check incoming links and parse profiles | [Links](src/com/dailyfreevpn/shop/Links.java), [TelegramLink](src/com/dailyfreevpn/shop/TelegramLink.java) and [Profile](src/com/dailyfreevpn/shop/Profile.java) |
| Store and read a profile on the device | [Vault](src/com/dailyfreevpn/shop/Vault.java) and [Access](src/com/dailyfreevpn/shop/Access.java) |
| Start and stop the Android VPN service | [TunnelService](src/com/dailyfreevpn/shop/TunnelService.java) |
| Pass the tunnel file descriptor to the native process | [Native launcher](jni/launch.c) |
| Track network changes and reject outdated results | [LinkMonitor](src/com/dailyfreevpn/shop/LinkMonitor.java) |

The Java files for link handling, profile parsing, network monitoring and the tunnel service, the C launcher and the native build script match the 2.9.1 project. Vault and Access are excerpts with unrelated methods omitted. The VPN engine is [Xray-core](https://github.com/XTLS/Xray-core/tree/cb0b20ee851d7fd68a903756b0c6ae3cd6486349). See its [license](../third_party/Xray-LICENSE) and the [dependency checksums](third_party/checksums).

## Run the checks

From this directory, use Bash and JDK 17. The four test programs use synthetic inputs. They run locally without an account, VPN credentials or a running server.

```sh
bash check.sh
```

The checks cover URL handling, profile parsing, Telegram key import and network transitions. For a compile check of the Android code, set `ANDROID_HOME` to an SDK with Platform 36 and Build Tools 35.0.0.

```sh
bash check.sh --android
```

[AndroidCompileOnly.java](tests/AndroidCompileOnly.java) supplies compile-time stand-ins for the app activity, resource IDs and translations. It is excluded from the released app. This check does not run an Android device or establish a VPN connection.

## Check the native files

On Linux x86-64, set `ANDROID_NDK_HOME` to NDK r28c. Use Go 1.27.5, Bash, curl, unzip, tar and GNU coreutils. [native.sh](native.sh) checks the pinned 64-bit archives and builds the two 32-bit engines from pinned upstream source when the verified files are absent from the cache. It also compiles the launcher for all four architectures.

```sh
bash native.sh
set -euo pipefail
for file in build/native/lib/*/*.so; do
    unzip -p ../downloads/DailyFreeVPN-Universal.apk "${file#build/native/}" | cmp - "$file"
done
```

The comparison covers the eight native files only. It does not verify the complete application or constitute an independent security audit. To report a problem, use [support](mailto:support@dailyfreevpn.com) and omit access keys, verification codes, receipts and personal details.
