# SecureChatV2 — Encrypted Multi-User Desktop Messenger

A complete Java 8+ Swing desktop messenger built as a standard **NetBeans Ant Java Application** using only core Java (`javax.swing`, `java.net`, `javax.crypto`, `java.security`) — no database and no external libraries.

## Features
- **Multi-user TCP Chat**: One Server (`ServerGUI`) supporting multiple concurrent Clients over `localhost` or LAN.
- **Authentication (`users.txt`)**: Register and Login with passwords hashed using **SHA-256 + 16-byte random salt** (no database).
- **AES-128 Encrypted Transport**: Every packet between client and server is encrypted with `AES/CBC/PKCS5Padding` and a random 16-byte IV per message, shown via the **🔒 Secure** badge in the UI.
- **Group Chat & Private Messaging**:
  - Group room visible to all connected users.
  - Private 1-to-1 chat by clicking any online user in the sidebar **or** typing `/w <username> <message>`.
- **Live Online Users & Notifications**: Real-time online user list with join/leave system notifications.
- **Per-User Chat History**: Automatically saved locally to `chat_history/<username>_history.txt` and reloaded on login.
- **Modern Swing UI**: Custom rounded panels/buttons, Nimbus styling, timestamps on every message, own messages aligned right, others on the left, and `Enter` key to send.

---

## Package Structure
```text
SecureChatV2/
├── build.xml
├── manifest.mf
├── nbproject/
│   ├── build-impl.xml
│   ├── genfiles.properties
│   ├── project.properties
│   └── project.xml
└── src/
    ├── securechatv2/
    │   └── Main.java              # NetBeans default launcher (Server or Client)
    ├── securechat/common/
    │   ├── Message.java           # Packet model + serialization
    │   ├── CryptoUtil.java        # AES-128 CBC encryption + SHA-256 salted hashing
    │   └── FileUtil.java          # users.txt auth & chat_history/*.txt persistence
    ├── securechat/server/
    │   ├── ServerMain.java        # TCP accept loop, routing, user registry
    │   ├── ClientHandler.java     # Per-client worker thread
    │   └── ServerGUI.java         # Server dashboard (start/stop, port, client list, log)
    └── securechat/client/
        ├── ClientMain.java        # Client entry point & shared rounded Swing components
        ├── ClientConnection.java  # Socket + background reader thread
        ├── LoginFrame.java        # Login / Register screen
        └── ChatFrame.java         # Main chat window, bubbles, sidebar, emoji picker
```

---

## How to Open in NetBeans
1. Open **Apache NetBeans**.
2. Go to **File > Open Project...**
3. Browse to `SecureChatV2` and click **Open Project**.
4. Right-click the project and select **Clean and Build** (optional, NetBeans compiles automatically).

---

## How to Run the Server
**Option A (NetBeans — Recommended):**
1. Expand `Source Packages > securechat.server`.
2. Right-click `ServerMain.java` and choose **Run File** (`Shift+F6`).
3. Verify the Port is `5555` (or enter another port between `1024–65535`) and click **Start Server**.
4. Confirm the status badge turns green (`● ONLINE (:5555)`).

**Option B (Using the Project Run Button):**
- Press **F6** (Run Project) to open `SecureChatV2 Launcher`, then click **Launch Server Console**.

---

## How to Run 2–3 Clients
1. In NetBeans, expand `Source Packages > securechat.client`.
2. Right-click `ClientMain.java` and click **Run File** (`Shift+F6`) to launch **Client 1**.
3. Repeat **Run File** on `ClientMain.java` once or twice more to open **Client 2** and **Client 3** (or press **F6** and click **Launch Chat Client**).
4. *(Optional LAN testing)*: On another computer on the same Wi-Fi/LAN, replace `localhost` in the Server IP box with the **LAN IP** shown on the Server Console.

---

## Step-by-Step Testing Guide
1. **Register Users**:
   - In Client 1: enter Username `alice`, Password `pass1234`, click **Register New Account**.
   - In Client 2: enter Username `bob`, Password `pass1234`, click **Register New Account**.
   - In Client 3: enter Username `charlie`, Password `pass1234`, click **Register New Account**.
   - Check the project folder: `users.txt` now contains `alice`, `bob`, and `charlie` with salted SHA-256 hashes (no plaintext passwords).
2. **Verify Live Online List & Notifications**:
   - All 3 clients show `Online Users (3)` in the sidebar, and join notifications appear in the chat feed.
   - ServerGUI displays all 3 connected clients and timestamped activity logs.
3. **Test Group Chat**:
   - In `alice`'s window, type `Hello everyone!` and press `Enter`.
   - `alice` sees her bubble on the **right** (indigo) with timestamp; `bob` and `charlie` see it on the **left** (white) with timestamp.
4. **Test Private Messaging (Two Ways)**:
   - **Click Sidebar**: In `alice`'s sidebar, click `bob`, type `Secret hello!`, and press `Enter`. Only `alice` and `bob` see the purple `[Private]` bubble (`charlie` does not). Click **Return to Group** when done.
   - **Slash Command**: In `bob`'s window, type `/w charlie Hey Charlie!` and press `Enter`. Only `bob` and `charlie` see the private message.
5. **Test Chat History Persistence**:
   - Close `alice`'s window (or click **Logout**), then log back in as `alice` with `pass1234`.
   - Her previous messages automatically reload from `chat_history/alice_history.txt`.
6. **Test Error Handling**:
   - Try registering `alice` again -> shows `"Username 'alice' is already taken."`
   - Try logging in as `bob` with wrong password -> shows `"Incorrect password. Please try again."`
   - Try logging in as `bob` in a second window while `bob` is already online -> blocked as duplicate active session.
   - Click **Stop Server** on `ServerGUI` -> connected clients cleanly detect the disconnect and offer to return to Login.

---

## Optional: Compile & Run from Terminal (Windows)
From inside `SecureChatV2`:
```bat
mkdir build\classes
javac -source 1.8 -target 1.8 -encoding UTF-8 -d build\classes src\securechat\common\*.java src\securechat\server\*.java src\securechat\client\*.java src\securechatv2\*.java
```
Run Server:
```bat
java -cp build\classes securechat.server.ServerMain
```
Run Client:
```bat
java -cp build\classes securechat.client.ClientMain
```
