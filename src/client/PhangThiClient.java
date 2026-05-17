package client;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URI;
import java.net.URISyntaxException;

/**
 * PhangThiClient - WebSocket Client with a modern Swing GUI
 */
public class PhangThiClient extends JFrame {

    private WebSocketClient webSocketClient;

    // UI Components
    private JTextField txtIp;
    private JTextField txtPort;
    private JButton btnConnect;
    private JLabel lblStatus;
    private JTextArea txtOutput;
    private JTextField txtCustomCommand;
    private JButton btnSend;

    // Predefined commands
    private final String[] predefinedCommands = {
            "PING"
    };

    public PhangThiClient() {
        setTitle("Hệ Thống Phân Công Coi Thi - Client");
        setSize(800, 600);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null); // Center on screen

        // Setup UI
        initUI();

        // Disconnect when window closes
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                disconnect();
            }
        });
    }

    private void initUI() {
        // Main Font and Colors
        Font mainFont = new Font("Segoe UI", Font.PLAIN, 14);
        Font boldFont = new Font("Segoe UI", Font.BOLD, 14);
        Color primaryColor = new Color(41, 128, 185); // Modern blue
        Color bgColor = new Color(245, 246, 250);

        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(new EmptyBorder(15, 15, 15, 15));
        mainPanel.setBackground(bgColor);

        // --- 1. Connection Panel (Top) ---
        JPanel pnlConnection = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        pnlConnection.setBackground(bgColor);
        pnlConnection.setBorder(createCustomBorder("Kết nối Server", boldFont, primaryColor));

        pnlConnection.add(createLabel("IP Server:", mainFont));
        txtIp = createTextField("192.168.1.100", 12, mainFont);
        pnlConnection.add(txtIp);

        pnlConnection.add(createLabel("Port:", mainFont));
        txtPort = createTextField("8887", 5, mainFont);
        pnlConnection.add(txtPort);

        btnConnect = createButton("Kết Nối", primaryColor, Color.BLACK, boldFont);
        btnConnect.addActionListener(e -> toggleConnection());
        pnlConnection.add(btnConnect);

        lblStatus = createLabel(" Chưa kết nối", boldFont);
        lblStatus.setForeground(Color.RED);
        pnlConnection.add(lblStatus);

        mainPanel.add(pnlConnection, BorderLayout.NORTH);

        // --- 2. Output Panel (Center) ---
        JPanel pnlOutput = new JPanel(new BorderLayout());
        pnlOutput.setBackground(bgColor);
        pnlOutput.setBorder(createCustomBorder("Kết quả trả về", boldFont, primaryColor));

        txtOutput = new JTextArea();
        txtOutput.setFont(new Font("Consolas", Font.PLAIN, 14));
        txtOutput.setEditable(false);
        txtOutput.setBackground(new Color(45, 52, 54)); // Dark background for code
        txtOutput.setForeground(new Color(0, 210, 211)); // Cyan text
        txtOutput.setMargin(new Insets(10, 10, 10, 10));

        JScrollPane scrollPane = new JScrollPane(txtOutput);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        pnlOutput.add(scrollPane, BorderLayout.CENTER);

        mainPanel.add(pnlOutput, BorderLayout.CENTER);

        // --- 3. Command Panel (Bottom) ---
        JPanel pnlCommand = new JPanel(new BorderLayout(10, 10));
        pnlCommand.setBackground(bgColor);
        pnlCommand.setBorder(createCustomBorder("Gửi lệnh", boldFont, primaryColor));

        // Quick buttons
        JPanel pnlQuickCmds = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 5));
        pnlQuickCmds.setBackground(bgColor);
        for (String cmd : predefinedCommands) {
            JButton btn = createButton(cmd, new Color(52, 152, 219), Color.BLACK, mainFont);
            btn.addActionListener(e -> sendCommand(cmd));
            pnlQuickCmds.add(btn);
        }

        // Button Thêm dữ liệu
        JButton btnThemDuLieu = createButton("Thêm Dữ Liệu", new Color(241, 196, 15), Color.BLACK, boldFont);
        btnThemDuLieu.addActionListener(e -> showImportDialog());
        pnlQuickCmds.add(btnThemDuLieu);

        // Button Phân công & Xuất Excel
        JButton btnPhanCong = createButton("Phân Công & Xuất Excel", new Color(155, 89, 182), Color.BLACK, boldFont);
        btnPhanCong.addActionListener(e -> showPhanCongDialog());
        pnlQuickCmds.add(btnPhanCong);

        pnlCommand.add(pnlQuickCmds, BorderLayout.NORTH);

        // Custom command input
        JPanel pnlCustomCmd = new JPanel(new BorderLayout(5, 5));
        pnlCustomCmd.setBackground(bgColor);
        txtCustomCommand = createTextField("", 0, mainFont);
        txtCustomCommand.addActionListener(e -> sendCommand(txtCustomCommand.getText()));
        btnSend = createButton("Gửi", new Color(46, 204, 113), Color.BLACK, boldFont);
        btnSend.addActionListener(e -> sendCommand(txtCustomCommand.getText()));

        pnlCustomCmd.add(txtCustomCommand, BorderLayout.CENTER);
        pnlCustomCmd.add(btnSend, BorderLayout.EAST);

        pnlCommand.add(pnlCustomCmd, BorderLayout.CENTER);

        mainPanel.add(pnlCommand, BorderLayout.SOUTH);

        add(mainPanel);
    }

    private void showImportDialog() {
        if (webSocketClient == null || !webSocketClient.isOpen()) {
            JOptionPane.showMessageDialog(this, "Vui lòng kết nối đến Server trước khi Import!", "Lỗi", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Chọn file Excel chứa dữ liệu");
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Excel Files", "xlsx"));
        
        int userSelection = fileChooser.showOpenDialog(this);
        
        if (userSelection == JFileChooser.APPROVE_OPTION) {
            java.io.File fileToImport = fileChooser.getSelectedFile();
            log("\n> Đang nạp và mã hóa file Excel để gửi lên Server...");
            try {
                byte[] fileBytes = java.nio.file.Files.readAllBytes(fileToImport.toPath());
                String base64Data = java.util.Base64.getEncoder().encodeToString(fileBytes);
                webSocketClient.send("IMPORT_EXCEL_B64:" + base64Data);
            } catch (java.io.IOException ex) {
                JOptionPane.showMessageDialog(this, "Không thể đọc file: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void showPhanCongDialog() {
        if (webSocketClient == null || !webSocketClient.isOpen()) {
            JOptionPane.showMessageDialog(this, "Chưa kết nối đến Server!", "Lỗi", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JPanel panel = new JPanel(new GridLayout(3, 2, 10, 10));
        panel.add(new JLabel("Số lượng phòng thi (n):"));
        JTextField txtN = new JTextField("10");
        panel.add(txtN);

        panel.add(new JLabel("Số lượng giám thị (m):"));
        JTextField txtM = new JTextField("25");
        panel.add(txtM);

        panel.add(new JLabel("Ca thi:"));
        JTextField txtCa = new JTextField("1");
        panel.add(txtCa);

        int result = JOptionPane.showConfirmDialog(this, panel, "Nhập thông số Phân Công",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION) {
            String nStr = txtN.getText().trim();
            String mStr = txtM.getText().trim();
            String caStr = txtCa.getText().trim();
            if (nStr.isEmpty() || mStr.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Vui lòng nhập đủ thông tin!", "Lỗi", JOptionPane.ERROR_MESSAGE);
                return;
            }
            // Gửi lệnh PHANCONG n m ca
            sendCommand("PHANCONG " + nStr + " " + mStr + " " + caStr);
        }
    }

    // --- Helper UI Methods ---
    private JLabel createLabel(String text, Font font) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(font);
        return lbl;
    }

    private JTextField createTextField(String text, int columns, Font font) {
        JTextField txt = new JTextField(text, columns);
        txt.setFont(font);
        txt.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(189, 195, 199), 1, true),
                new EmptyBorder(5, 5, 5, 5)
        ));
        return txt;
    }

    private JButton createButton(String text, Color bg, Color fg, Font font) {
        JButton btn = new JButton(text);
        btn.setFont(font);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(bg.darker(), 1, true),
                new EmptyBorder(8, 15, 8, 15)
        ));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private TitledBorder createCustomBorder(String title, Font font, Color color) {
        TitledBorder border = BorderFactory.createTitledBorder(
                new LineBorder(color, 2, true), title);
        border.setTitleFont(font);
        border.setTitleColor(color);
        return border;
    }

    // --- Logic Methods ---

    private void toggleConnection() {
        if (webSocketClient != null && webSocketClient.isOpen()) {
            disconnect();
        } else {
            connect();
        }
    }

    private void connect() {
        String ip = txtIp.getText().trim();
        String port = txtPort.getText().trim();

        if (ip.isEmpty() || port.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập IP và Port!", "Lỗi", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String uriStr = "ws://" + ip + ":" + port;
        try {
            URI uri = new URI(uriStr);
            webSocketClient = new WebSocketClient(uri) {
                @Override
                public void onOpen(ServerHandshake handshakedata) {
                    SwingUtilities.invokeLater(() -> {
                        lblStatus.setText(" Đã kết nối");
                        lblStatus.setForeground(new Color(39, 174, 96));
                        btnConnect.setText("Ngắt Kết Nối");
                        btnConnect.setBackground(new Color(231, 76, 60));
                        log("✅ Kết nối Server thành công: " + uriStr);
                    });
                }

                @Override
                public void onMessage(String message) {
                    SwingUtilities.invokeLater(() -> {
                        if (message.contains("\"status\":\"confirm\"")) {
                            // Xử lý xác nhận ghi đè ca thi
                            String msgContent = "Bạn có chắc chắn muốn ghi đè?";
                            String cmdContent = "";
                            try {
                                // Extract thô sơ
                                int msgStart = message.indexOf("\"message\":\"") + 11;
                                int msgEnd = message.indexOf("\"", msgStart);
                                msgContent = message.substring(msgStart, msgEnd);
                                
                                int cmdStart = message.indexOf("\"command\":\"") + 11;
                                int cmdEnd = message.indexOf("\"", cmdStart);
                                cmdContent = message.substring(cmdStart, cmdEnd);
                            } catch (Exception e) {}
                            
                            int dialogResult = JOptionPane.showConfirmDialog(PhangThiClient.this, 
                                msgContent, "Xác nhận ghi đè", JOptionPane.YES_NO_OPTION);
                            
                            if (dialogResult == JOptionPane.YES_OPTION && !cmdContent.isEmpty()) {
                                webSocketClient.send(cmdContent);
                            } else {
                                log("\n❌ Đã hủy lệnh phân công.");
                            }
                        } else if (message.contains("\"log\":")) {
                            String logContent = message.replace("{\"log\":\"", "").replace("\"}", "");
                            log(logContent);
                        } else if (message.contains("\"files\":") && message.contains("\"base64\":")) {
                            // Xử lý dữ liệu Excel từ Server
                            handleExcelDownload(message);
                        } else {
                            log("\n[Server]:\n" + formatJson(message));
                        }
                    });
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                    SwingUtilities.invokeLater(() -> {
                        lblStatus.setText(" Đã ngắt kết nối");
                        lblStatus.setForeground(Color.RED);
                        btnConnect.setText("Kết Nối");
                        btnConnect.setBackground(new Color(41, 128, 185));
                        log("❌ Mất kết nối. Code: " + code + ", Lý do: " + reason);
                    });
                }

                @Override
                public void onError(Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        log("⚠️ Lỗi: " + ex.getMessage());
                    });
                }
            };

            log("Đang kết nối đến " + uriStr + "...");
            webSocketClient.connect();

        } catch (URISyntaxException e) {
            JOptionPane.showMessageDialog(this, "URI không hợp lệ: " + e.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void disconnect() {
        if (webSocketClient != null) {
            webSocketClient.close();
            webSocketClient = null;
        }
    }

    private void sendCommand(String cmd) {
        cmd = cmd.trim();
        if (cmd.isEmpty()) return;

        if (webSocketClient != null && webSocketClient.isOpen()) {
            log("\n> Gửi lệnh: " + cmd);
            webSocketClient.send(cmd);
            txtCustomCommand.setText("");
        } else {
            JOptionPane.showMessageDialog(this, "Chưa kết nối đến Server!", "Lỗi", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void handleExcelDownload(String jsonResponse) {
        try {
            // Parse JSON để lấy message
            int msgStart = jsonResponse.indexOf("\"message\":\"") + 11;
            int msgEnd = jsonResponse.indexOf("\"", msgStart);
            String message = jsonResponse.substring(msgStart, msgEnd);
            
            // Lấy danh sách files
            java.util.List<java.util.Map<String, String>> files = new java.util.ArrayList<>();
            int filesIdx = jsonResponse.indexOf("\"files\":[");
            if (filesIdx != -1) {
                int filesEnd = jsonResponse.indexOf("]", filesIdx);
                String filesStr = jsonResponse.substring(filesIdx + 9, filesEnd);
                
                // Parse từng file
                int idx = 0;
                while (idx < filesStr.length()) {
                    int fileStart = filesStr.indexOf("{", idx);
                    int fileEnd = filesStr.indexOf("}", fileStart);
                    if (fileStart == -1) break;
                    
                    String fileObj = filesStr.substring(fileStart + 1, fileEnd);
                    
                    // Lấy fileName
                    int fnStart = fileObj.indexOf("\"fileName\":\"") + 12;
                    int fnEnd = fileObj.indexOf("\"", fnStart);
                    String fileName = fileObj.substring(fnStart, fnEnd);
                    
                    // Lấy base64
                    int b64Start = fileObj.indexOf("\"base64\":\"") + 10;
                    int b64End = fileObj.lastIndexOf("\"");
                    String base64Data = fileObj.substring(b64Start, b64End);
                    
                    java.util.Map<String, String> fileMap = new java.util.HashMap<>();
                    fileMap.put("fileName", fileName);
                    fileMap.put("base64", base64Data);
                    files.add(fileMap);
                    
                    idx = fileEnd + 1;
                }
            }
            
            // Nếu có file, hiển thị dialog để chọn thư mục lưu
            if (!files.isEmpty()) {
                log("\n✅ Nhận được " + files.size() + " file Excel từ Server");
                log("Đang chọn thư mục để lưu file...");
                
                JFileChooser folderChooser = new JFileChooser();
                folderChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
                folderChooser.setDialogTitle("Chọn thư mục lưu file Excel");
                
                int result = folderChooser.showSaveDialog(PhangThiClient.this);
                
                if (result == JFileChooser.APPROVE_OPTION) {
                    java.io.File targetFolder = folderChooser.getSelectedFile();
                    
                    for (java.util.Map<String, String> file : files) {
                        String fileName = file.get("fileName");
                        String base64Data = file.get("base64");
                        
                        try {
                            byte[] excelData = java.util.Base64.getDecoder().decode(base64Data);
                            java.io.File excelFile = new java.io.File(targetFolder, fileName);
                            java.nio.file.Files.write(excelFile.toPath(), excelData);
                            log("✅ Đã lưu: " + excelFile.getAbsolutePath());
                        } catch (Exception e) {
                            log("❌ Lỗi lưu file " + fileName + ": " + e.getMessage());
                        }
                    }
                    
                    log("\n✅ " + message);
                    JOptionPane.showMessageDialog(PhangThiClient.this, 
                        "Đã lưu " + files.size() + " file Excel thành công!", 
                        "Thành công", JOptionPane.INFORMATION_MESSAGE);
                } else {
                    log("❌ Đã hủy lưu file.");
                }
            } else {
                log("\n[Server]: " + message);
            }
        } catch (Exception e) {
            log("❌ Lỗi xử lý dữ liệu Excel: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void log(String msg) {
        txtOutput.append(msg + "\n");
        // Tự động cuộn xuống cuối
        txtOutput.setCaretPosition(txtOutput.getDocument().getLength());
    }

    // ── Format JSON đơn giản ──
    private String formatJson(String json) {
        if (!json.startsWith("{") && !json.startsWith("[")) {
            return json;
        }
        StringBuilder sb = new StringBuilder();
        int indent = 0;
        for (char c : json.toCharArray()) {
            if (c == '[' || c == '{') {
                sb.append(c).append("\n").append("  ".repeat(++indent));
            } else if (c == ']' || c == '}') {
                sb.append("\n").append("  ".repeat(--indent)).append(c);
            } else if (c == ',') {
                sb.append(c).append("\n").append("  ".repeat(indent));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        // Cài đặt Look and Feel hệ thống để GUI đẹp hơn
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ex) {
            ex.printStackTrace();
        }

        SwingUtilities.invokeLater(() -> {
            PhangThiClient client = new PhangThiClient();
            client.setVisible(true);
        });
    }
}
