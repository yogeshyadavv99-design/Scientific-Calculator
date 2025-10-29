import java.awt.*;
import java.sql.*;
import java.text.DecimalFormat;
import javax.swing.*;

/**
 * Scientific Calculator with Swing and JDBC (MySQL) integration.
 * Features:
 * - Basic binary ops (+ - * / %) with immediate execution model
 * - Scientific functions (sin, cos, tan, sqrt, pow, log, ln, 1/x)
 * - Keeps calculation history in a MySQL table `calculations`
 *
 * How it saves: when user presses '=' the expression and result are saved to the DB.
 * Update DB_URL, DB_USER, DB_PASS constants below with your MySQL credentials.
 *
 * Requirements: mysql-connector-java on the classpath.
 */
public class ScientificCalculatorWithJDBC extends JFrame {
    private JTextField display;
    private double firstOperand = 0;
    private String operator = "";
    private boolean startNewNumber = true;
    private DecimalFormat df = new DecimalFormat("0.##########");

    // TODO: change these to match your MySQL server
    private static final String DB_URL = "jdbc:mysql://localhost:3306/calculator_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    private static final String DB_USER = "root";
    private static final String DB_PASS = "975544";

    private Connection conn;

    public ScientificCalculatorWithJDBC() {
        super("Scientific Calculator with MySQL History");
        initUI();
        initDBConnection();
        setSize(420, 520);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
    }

    private void initUI() {
        display = new JTextField("0");
        display.setFont(new Font("SansSerif", Font.BOLD, 24));
        display.setHorizontalAlignment(SwingConstants.RIGHT);
        display.setEditable(false);
        display.setBackground(Color.WHITE);

        JPanel buttonPanel = new JPanel(new GridLayout(7, 5, 5, 5));
        String[] buttons = {
            "MC", "MR", "C", "←", "/",
            "7", "8", "9", "*", "%",
            "4", "5", "6", "-", "sqrt",
            "1", "2", "3", "+", "pow",
            "+/-", "0", ".", "=", "1/x",
            "sin", "cos", "tan", "log", "ln",
            "Hist", "ClearHist", "Exit", " ", " "
        };

        for (String text : buttons) {
            if (text.equals(" ")) { buttonPanel.add(new JLabel()); continue; }
            JButton b = new JButton(text);
            b.setFont(new Font("SansSerif", Font.PLAIN, 14));
            b.addActionListener(e -> onButtonPress(text));
            buttonPanel.add(b);
        }

        getContentPane().setLayout(new BorderLayout(8, 8));
        getContentPane().add(display, BorderLayout.NORTH);
        getContentPane().add(buttonPanel, BorderLayout.CENTER);
    }

    private void onButtonPress(String text) {
        try {
            switch (text) {
                case "C": clearAll(); break;
                case "←": backspace(); break;
                case "+": case "-": case "*": case "/": case "%":
                    setOperator(text); break;
                case "=": computeResult(); break;
                case ".": appendDot(); break;
                case "+/-": toggleSign(); break;
                case "sqrt": applyUnaryOp(Math::sqrt, "sqrt"); break;
                case "1/x": reciprocal(); break;
                case "pow": setOperator("^"); break;
                case "sin": applyAngleFunc(Math::sin, "sin"); break;
                case "cos": applyAngleFunc(Math::cos, "cos"); break;
                case "tan": applyAngleFunc(Math::tan, "tan"); break;
                case "log": applyUnaryOp(x -> Math.log10(x), "log10"); break;
                case "ln": applyUnaryOp(Math::log, "ln"); break;
                case "Hist": showHistory(); break;
                case "ClearHist": clearHistory(); break;
                case "MC": /* Memory clear not implemented */ break;
                case "MR": /* Memory recall not implemented */ break;
                case "Exit": closeAndExit(); break;
                default:
                    // digits
                    if (text.matches("\\d")) appendDigit(text);
                    break;
            }
        } catch (Exception ex) {
            display.setText("Error");
            startNewNumber = true;
        }
    }

    private void appendDigit(String d) {
        if (startNewNumber) {
            display.setText(d);
            startNewNumber = false;
        } else {
            display.setText(display.getText().equals("0") ? d : display.getText() + d);
        }
    }

    private void appendDot() {
        if (startNewNumber) {
            display.setText("0.");
            startNewNumber = false;
        } else if (!display.getText().contains(".")) {
            display.setText(display.getText() + ".");
        }
    }

    private void toggleSign() {
        String t = display.getText();
        if (t.equals("0")) return;
        if (t.startsWith("-")) display.setText(t.substring(1));
        else display.setText("-" + t);
    }

    private void clearAll() {
        display.setText("0");
        firstOperand = 0;
        operator = "";
        startNewNumber = true;
    }

    private void backspace() {
        if (startNewNumber) return;
        String t = display.getText();
        if (t.length() <= 1) display.setText("0");
        else display.setText(t.substring(0, t.length() - 1));
    }

    private void setOperator(String op) {
        try {
            firstOperand = Double.parseDouble(display.getText());
        } catch (NumberFormatException e) {
            firstOperand = 0;
        }
        operator = op;
        startNewNumber = true;
    }

    private void computeResult() {
        double second = 0;
        try {
            second = Double.parseDouble(display.getText());
        } catch (NumberFormatException e) {
            second = 0;
        }
        double result = 0;
        String expr = "";
        switch (operator) {
            case "+": result = firstOperand + second; expr = df.format(firstOperand) + " + " + df.format(second); break;
            case "-": result = firstOperand - second; expr = df.format(firstOperand) + " - " + df.format(second); break;
            case "*": result = firstOperand * second; expr = df.format(firstOperand) + " * " + df.format(second); break;
            case "/": result = firstOperand / second; expr = df.format(firstOperand) + " / " + df.format(second); break;
            case "%": result = firstOperand % second; expr = df.format(firstOperand) + " % " + df.format(second); break;
            case "^": result = Math.pow(firstOperand, second); expr = df.format(firstOperand) + " ^ " + df.format(second); break;
            default:
                // no operator, just keep value
                result = second;
                expr = df.format(second);
                break;
        }
        display.setText(df.format(result));
        startNewNumber = true;
        operator = "";

        // save to DB
        saveCalculation(expr, df.format(result));
    }

    private void applyUnaryOp(java.util.function.DoubleUnaryOperator op, String name) {
        try {
            double val = Double.parseDouble(display.getText());
            double res = op.applyAsDouble(val);
            String expr = name + "(" + df.format(val) + ")";
            display.setText(df.format(res));
            startNewNumber = true;
            saveCalculation(expr, df.format(res));
        } catch (NumberFormatException ex) {
            display.setText("Error");
        }
    }

    private void applyAngleFunc(java.util.function.DoubleUnaryOperator trig, String name) {
        try {
            double deg = Double.parseDouble(display.getText());
            double rad = Math.toRadians(deg);
            double res = trig.applyAsDouble(rad);
            String expr = name + "(" + df.format(deg) + "°)";
            display.setText(df.format(res));
            startNewNumber = true;
            saveCalculation(expr, df.format(res));
        } catch (NumberFormatException ex) {
            display.setText("Error");
        }
    }

    private void reciprocal() {
        try {
            double val = Double.parseDouble(display.getText());
            double res = 1.0 / val;
            String expr = "1/(" + df.format(val) + ")";
            display.setText(df.format(res));
            startNewNumber = true;
            saveCalculation(expr, df.format(res));
        } catch (NumberFormatException ex) {
            display.setText("Error");
        }
    }

    private void showHistory() {
        if (conn == null) {
            JOptionPane.showMessageDialog(this, "DB not connected. History unavailable.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        String sql = "SELECT id, expression, result, created_at FROM calculations ORDER BY created_at DESC LIMIT 100";
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                sb.append(rs.getInt("id")).append(" : ")
                  .append(rs.getString("expression")).append(" = ")
                  .append(rs.getString("result")).append("  (")
                  .append(rs.getTimestamp("created_at")).append(")\n");
            }
        } catch (SQLException e) {
            sb.append("Error reading history: ").append(e.getMessage());
        }
        JTextArea area = new JTextArea(sb.toString());
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "History (latest 100)", JOptionPane.INFORMATION_MESSAGE);
    }

    private void clearHistory() {
        if (conn == null) {
            JOptionPane.showMessageDialog(this, "DB not connected.");
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this, "Delete all history?", "Confirm", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        String sql = "TRUNCATE TABLE calculations";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.executeUpdate();
            JOptionPane.showMessageDialog(this, "History cleared.");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error clearing history: " + e.getMessage());
        }
    }

    private void closeAndExit() {
        try { if (conn != null && !conn.isClosed()) conn.close(); } catch (SQLException ignored) {}
        System.exit(0);
    }

    // ----------------- JDBC methods -----------------
    private void initDBConnection() {
        try {
            conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
            // ensure table exists
            String create = "CREATE TABLE IF NOT EXISTS calculations ("
                    + "id INT AUTO_INCREMENT PRIMARY KEY,"
                    + "expression VARCHAR(255),"
                    + "result VARCHAR(100),"
                    + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)";
            try (Statement st = conn.createStatement()) { st.execute(create); }
        } catch (SQLException e) {
            conn = null;
            System.err.println("DB connection failed: " + e.getMessage());
            // not fatal -- calculator still works locally
        }
    }

    private void saveCalculation(String expr, String result) {
        if (conn == null) return;
        String sql = "INSERT INTO calculations(expression, result) VALUES(?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, expr);
            ps.setString(2, result);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Failed to save calc: " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ScientificCalculatorWithJDBC app = new ScientificCalculatorWithJDBC();
            app.setVisible(true);
        });
    }
}
