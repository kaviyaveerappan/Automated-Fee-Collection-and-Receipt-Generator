// STUDENT FEE MANAGEMENT SYSTEM - ENHANCED WITH EMAIL & SMS REMINDERS
// Single file that runs directly in VS Code without any external server

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Random;
import java.util.concurrent.Executors;

public class FeeManagementSystem {
    
    // In-memory data storage
    private static Map<String, Student> students = new HashMap<>();
    private static Map<String, String> adminCredentials = new HashMap<>();
    private static Map<String, String> captchaStore = new HashMap<>();
    private static int studentIdCounter = 1001;
    private static int receiptCounter = 1001;
    
    public static void main(String[] args) {
        // Initialize default admin
        adminCredentials.put("admin", "admin123");
        
        // Add sample students
        addSampleData();
        
        // Try multiple ports if 9090 is in use
        HttpServer server = null;
        int[] ports = {9090, 8080, 8081, 8082, 9091, 9092};
        int selectedPort = 0;
        
        for (int port : ports) {
            try {
                server = HttpServer.create(new InetSocketAddress(port), 0);
                selectedPort = port;
                break;
            } catch (IOException e) {
                System.out.println("Port " + port + " is in use, trying next port...");
            }
        }
        
        if (server == null) {
            System.err.println("ERROR: Could not find an available port. Please close other applications and try again.");
            return;
        }
        
        server.createContext("/", new MainHandler());
        server.createContext("/login", new LoginHandler());
        server.createContext("/admin/dashboard", new AdminDashboardHandler());
        server.createContext("/admin/addstudent", new AddStudentHandler());
        server.createContext("/admin/sendreminder", new SendReminderHandler());
        server.createContext("/student/dashboard", new StudentDashboardHandler());
        server.createContext("/student/payfee", new PayFeeHandler());
        server.createContext("/student/updateprofile", new UpdateProfileHandler());
        server.createContext("/student/downloadreceipt", new DownloadReceiptHandler());
        server.createContext("/student/generatecaptcha", new GenerateCaptchaHandler());
        server.createContext("/logout", new LogoutHandler());
        
        server.setExecutor(Executors.newFixedThreadPool(10));
        server.start();
        
        System.out.println("========================================");
        System.out.println("Server started on http://localhost:" + selectedPort);
        System.out.println("========================================");
        System.out.println("Default Admin:");
        System.out.println("  Username: admin");
        System.out.println("  Password: admin123");
        System.out.println("----------------------------------------");
        System.out.println("Sample Students:");
        System.out.println("  Username: student1, Password: pass123");
        System.out.println("  Username: student2, Password: pass123");
        System.out.println("========================================");
        System.out.println("\nPress Ctrl+C to stop the server");
    }
    
    // ========================================
    // DATA MODELS
    // ========================================
    
    static class Student {
        String id;
        String name;
        String email;
        String phone;
        String course;
        String username;
        String password;
        double totalFee;
        double paidFee;
        double pendingFee;
        List<Payment> payments;
        
        public Student(String id, String name, String email, String phone, 
                      String course, String username, String password, double totalFee) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.phone = phone;
            this.course = course;
            this.username = username;
            this.password = password;
            this.totalFee = totalFee;
            this.paidFee = 0;
            this.pendingFee = totalFee;
            this.payments = new ArrayList<>();
        }
    }
    
    static class Payment {
        String receiptNo;
        double amount;
        Date paymentDate;
        String upiId;
        String phoneNumber;
        
        public Payment(String receiptNo, double amount, Date paymentDate, String upiId, String phoneNumber) {
            this.receiptNo = receiptNo;
            this.amount = amount;
            this.paymentDate = paymentDate;
            this.upiId = upiId;
            this.phoneNumber = phoneNumber;
        }
    }
    
    static class Session {
        String username;
        String role;
        
        public Session(String username, String role) {
            this.username = username;
            this.role = role;
        }
    }
    
    private static Map<String, Session> sessions = new HashMap<>();
    
    // ========================================
    // SAMPLE DATA
    // ========================================
    
    private static void addSampleData() {
        Student s1 = new Student("STU1001", "Raj Kumar", "raj@email.com", 
                                "9876543210", "Computer Science", "student1", "pass123", 50000);
        s1.paidFee = 20000;
        s1.pendingFee = 30000;
        s1.payments.add(new Payment("REC1001", 20000, new Date(), "raj@paytm", "9876543210"));
        students.put("student1", s1);
        
        Student s2 = new Student("STU1002", "Priya Sharma", "priya@email.com", 
                                "9876543211", "Electronics", "student2", "pass123", 45000);
        s2.paidFee = 45000;
        s2.pendingFee = 0;
        s2.payments.add(new Payment("REC1002", 45000, new Date(), "priya@upi", "9876543211"));
        students.put("student2", s2);
        
        studentIdCounter = 1003;
        receiptCounter = 1003;
    }
    
    // ========================================
    // HANDLERS
    // ========================================
    
    static class MainHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String response = getLoginPage();
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, response.getBytes().length);
            OutputStream os = exchange.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }
    
    static class LoginHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equals(exchange.getRequestMethod())) {
                InputStreamReader isr = new InputStreamReader(exchange.getRequestBody());
                BufferedReader br = new BufferedReader(isr);
                String formData = br.readLine();
                
                Map<String, String> params = parseFormData(formData);
                String username = params.get("username");
                String password = params.get("password");
                String role = params.get("role");
                
                String sessionId = UUID.randomUUID().toString();
                
                if ("admin".equals(role) && adminCredentials.containsKey(username) 
                    && adminCredentials.get(username).equals(password)) {
                    sessions.put(sessionId, new Session(username, "admin"));
                    String response = getAdminDashboard(username, sessionId, "viewStudents");
                    sendResponseWithCookie(exchange, response, sessionId);
                } else if ("student".equals(role) && students.containsKey(username) 
                          && students.get(username).password.equals(password)) {
                    sessions.put(sessionId, new Session(username, "student"));
                    String response = getStudentDashboard(username, sessionId, "payFee");
                    sendResponseWithCookie(exchange, response, sessionId);
                } else {
                    String response = getLoginPage() + "<script>alert('Invalid credentials!');</script>";
                    sendResponse(exchange, response);
                }
            }
        }
    }
    
    static class AdminDashboardHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isAdmin(sessionId)) {
                sendResponse(exchange, getLoginPage());
                return;
            }
            
            String query = exchange.getRequestURI().getQuery();
            String section = "viewStudents";
            if (query != null && query.contains("section=")) {
                Map<String, String> params = parseFormData(query);
                section = params.get("section");
            }
            
            String response = getAdminDashboard(sessions.get(sessionId).username, sessionId, section);
            sendResponse(exchange, response);
        }
    }
    
    static class AddStudentHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isAdmin(sessionId)) {
                sendResponse(exchange, getLoginPage());
                return;
            }
            
            if ("POST".equals(exchange.getRequestMethod())) {
                InputStreamReader isr = new InputStreamReader(exchange.getRequestBody());
                BufferedReader br = new BufferedReader(isr);
                String formData = br.readLine();
                
                Map<String, String> params = parseFormData(formData);
                
                String id = "STU" + studentIdCounter++;
                Student newStudent = new Student(
                    id,
                    params.get("name"),
                    params.get("email"),
                    params.get("phone"),
                    params.get("course"),
                    params.get("username"),
                    params.get("password"),
                    Double.parseDouble(params.get("totalFee"))
                );
                
                students.put(params.get("username"), newStudent);
                
                String response = getAdminDashboard(sessions.get(sessionId).username, sessionId, "addStudent") 
                                + "<script>alert('Student added successfully! Username: " + params.get("username") + "');</script>";
                sendResponse(exchange, response);
            }
        }
    }
    
    static class SendReminderHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isAdmin(sessionId)) {
                sendResponse(exchange, getLoginPage());
                return;
            }
            
            if ("POST".equals(exchange.getRequestMethod())) {
                InputStreamReader isr = new InputStreamReader(exchange.getRequestBody());
                BufferedReader br = new BufferedReader(isr);
                String formData = br.readLine();
                
                Map<String, String> params = parseFormData(formData);
                String studentUsername = params.get("studentUsername");
                String reminderType = params.get("reminderType");
                
                Student student = students.get(studentUsername);
                if (student != null && student.pendingFee > 0) {
                    if ("email".equals(reminderType)) {
                        // Send Email Reminder
                        System.out.println("\n========== EMAIL REMINDER SENT ==========");
                        System.out.println("To: " + student.email);
                        System.out.println("Subject: Fee Payment Reminder - M.Kumarasamy College of Engineering");
                        System.out.println("------------------------------------------");
                        System.out.println("Dear " + student.name + ",");
                        System.out.println("");
                        System.out.println("This is a friendly reminder regarding your pending fee payment.");
                        System.out.println("");
                        System.out.println("Student ID: " + student.id);
                        System.out.println("Course: " + student.course);
                        System.out.println("Total Fee: ₹" + student.totalFee);
                        System.out.println("Amount Paid: ₹" + student.paidFee);
                        System.out.println("Pending Amount: ₹" + student.pendingFee);
                        System.out.println("");
                        System.out.println("Please make the payment at your earliest convenience.");
                        System.out.println("For any queries, contact the administration office.");
                        System.out.println("");
                        System.out.println("Regards,");
                        System.out.println("M.Kumarasamy College of Engineering, Karur");
                        System.out.println("==========================================\n");
                        
                        String response = getAdminDashboard(sessions.get(sessionId).username, sessionId, "pendingFees") 
                                        + "<script>alert('Email reminder sent successfully to " + student.email + "!');</script>";
                        sendResponse(exchange, response);
                    } else if ("sms".equals(reminderType)) {
                        // Send SMS Reminder
                        System.out.println("\n========== SMS REMINDER SENT ==========");
                        System.out.println("To: " + student.phone);
                        System.out.println("----------------------------------------");
                        System.out.println("Dear " + student.name + ",");
                        System.out.println("Your pending fee at M.Kumarasamy College");
                        System.out.println("of Engineering, Karur is ₹" + student.pendingFee);
                        System.out.println("Please pay at the earliest.");
                        System.out.println("- MKCE Administration");
                        System.out.println("========================================\n");
                        
                        String response = getAdminDashboard(sessions.get(sessionId).username, sessionId, "pendingFees") 
                                        + "<script>alert('SMS reminder sent successfully to " + student.phone + "!');</script>";
                        sendResponse(exchange, response);
                    }
                } else {
                    String response = getAdminDashboard(sessions.get(sessionId).username, sessionId, "pendingFees") 
                                    + "<script>alert('Student not found or no pending fees!');</script>";
                    sendResponse(exchange, response);
                }
            }
        }
    }
    
    static class StudentDashboardHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isStudent(sessionId)) {
                sendResponse(exchange, getLoginPage());
                return;
            }
            
            String query = exchange.getRequestURI().getQuery();
            String section = "payFee";
            if (query != null && query.contains("section=")) {
                Map<String, String> params = parseFormData(query);
                section = params.get("section");
            }
            
            String response = getStudentDashboard(sessions.get(sessionId).username, sessionId, section);
            sendResponse(exchange, response);
        }
    }
    
    static class GenerateCaptchaHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isStudent(sessionId)) {
                sendResponse(exchange, "{\"success\": false}");
                return;
            }
            
            String captcha = generateCaptcha();
            captchaStore.put(sessionId, captcha);
            
            String response = "{\"success\": true, \"captcha\": \"" + captcha + "\"}";
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.getBytes().length);
            OutputStream os = exchange.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }
    
    static class PayFeeHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isStudent(sessionId)) {
                sendResponse(exchange, getLoginPage());
                return;
            }
            
            if ("POST".equals(exchange.getRequestMethod())) {
                InputStreamReader isr = new InputStreamReader(exchange.getRequestBody());
                BufferedReader br = new BufferedReader(isr);
                String formData = br.readLine();
                
                Map<String, String> params = parseFormData(formData);
                double amount = Double.parseDouble(params.get("amount"));
                String upiId = params.get("upiId");
                String phoneNumber = params.get("phoneNumber");
                String captchaInput = params.get("captcha");
                
                String username = sessions.get(sessionId).username;
                Student student = students.get(username);
                
                // Validate captcha
                String storedCaptcha = captchaStore.get(sessionId);
                if (storedCaptcha == null || !storedCaptcha.equals(captchaInput)) {
                    String response = getStudentDashboard(username, sessionId, "payFee") 
                                    + "<script>alert('Invalid captcha! Please try again.');</script>";
                    sendResponse(exchange, response);
                    return;
                }
                
                // Validate UPI ID
                if (upiId == null || upiId.trim().isEmpty() || !upiId.contains("@")) {
                    String response = getStudentDashboard(username, sessionId, "payFee") 
                                    + "<script>alert('Please enter a valid UPI ID (e.g., name@upi)');</script>";
                    sendResponse(exchange, response);
                    return;
                }
                
                // Validate phone number
                if (phoneNumber == null || !phoneNumber.matches("\\d{10}")) {
                    String response = getStudentDashboard(username, sessionId, "payFee") 
                                    + "<script>alert('Please enter a valid 10-digit phone number!');</script>";
                    sendResponse(exchange, response);
                    return;
                }
                
                if (amount > student.pendingFee) {
                    String response = getStudentDashboard(username, sessionId, "payFee") 
                                    + "<script>alert('Amount exceeds pending fee! Your pending amount is ₹" + student.pendingFee + "');</script>";
                    sendResponse(exchange, response);
                    return;
                }
                
                if (amount <= 0) {
                    String response = getStudentDashboard(username, sessionId, "payFee") 
                                    + "<script>alert('Please enter a valid amount!');</script>";
                    sendResponse(exchange, response);
                    return;
                }
                
                String receiptNo = "REC" + receiptCounter++;
                Payment payment = new Payment(receiptNo, amount, new Date(), upiId, phoneNumber);
                student.payments.add(payment);
                student.paidFee += amount;
                student.pendingFee -= amount;
                
                // Clear captcha after successful payment
                captchaStore.remove(sessionId);
                
                System.out.println("\n========== PAYMENT CONFIRMATION ==========");
                System.out.println("M.Kumarasamy College of Engineering, Karur");
                System.out.println("------------------------------------------");
                System.out.println("Student: " + student.name);
                System.out.println("Amount Paid: ₹" + amount);
                System.out.println("UPI ID: " + upiId);
                System.out.println("Phone: " + phoneNumber);
                System.out.println("Receipt No: " + receiptNo);
                System.out.println("Remaining Balance: ₹" + student.pendingFee);
                System.out.println("==========================================\n");
                
                String response = getStudentDashboard(username, sessionId, "payFee") 
                                + "<script>alert('Payment successful!\\n\\nReceipt No: " + receiptNo + 
                                "\\nAmount Paid: ₹" + amount + "\\nUPI ID: " + upiId + 
                                "\\nPhone: " + phoneNumber + "\\nRemaining Balance: ₹" + student.pendingFee + "');</script>";
                sendResponse(exchange, response);
            }
        }
    }
    
    static class UpdateProfileHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isStudent(sessionId)) {
                sendResponse(exchange, getLoginPage());
                return;
            }
            
            if ("POST".equals(exchange.getRequestMethod())) {
                InputStreamReader isr = new InputStreamReader(exchange.getRequestBody());
                BufferedReader br = new BufferedReader(isr);
                String formData = br.readLine();
                
                Map<String, String> params = parseFormData(formData);
                String username = sessions.get(sessionId).username;
                Student student = students.get(username);
                
                student.name = params.get("name");
                student.email = params.get("email");
                student.phone = params.get("phone");
                student.course = params.get("course");
                
                String response = getStudentDashboard(username, sessionId, "editProfile") 
                                + "<script>alert('Profile updated successfully!');</script>";
                sendResponse(exchange, response);
            }
        }
    }
    
    static class DownloadReceiptHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId == null || !isStudent(sessionId)) {
                sendResponse(exchange, getLoginPage());
                return;
            }
            
            String query = exchange.getRequestURI().getQuery();
            Map<String, String> params = parseFormData(query);
            String receiptNo = params.get("receiptNo");
            
            String username = sessions.get(sessionId).username;
            Student student = students.get(username);
            
            Payment payment = null;
            for (Payment p : student.payments) {
                if (p.receiptNo.equals(receiptNo)) {
                    payment = p;
                    break;
                }
            }
            
            if (payment != null) {
                String receipt = generateReceipt(student, payment);
                exchange.getResponseHeaders().set("Content-Type", "text/html");
                exchange.sendResponseHeaders(200, receipt.getBytes().length);
                OutputStream os = exchange.getResponseBody();
                os.write(receipt.getBytes());
                os.close();
            }
        }
    }
    
    static class LogoutHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String sessionId = getSessionId(exchange);
            if (sessionId != null) {
                sessions.remove(sessionId);
                captchaStore.remove(sessionId);
            }
            String response = getLoginPage() + "<script>alert('Logged out successfully!');</script>";
            exchange.getResponseHeaders().set("Set-Cookie", "sessionId=; Max-Age=0; Path=/");
            sendResponse(exchange, response);
        }
    }
    
    // ========================================
    // UTILITY METHODS
    // ========================================
    
    private static String generateCaptcha() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        Random random = new Random();
        StringBuilder captcha = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            captcha.append(chars.charAt(random.nextInt(chars.length())));
        }
        return captcha.toString();
    }
    
    private static String getSessionId(HttpExchange exchange) {
        String cookie = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookie != null && cookie.contains("sessionId=")) {
            return cookie.split("sessionId=")[1].split(";")[0];
        }
        return null;
    }
    
    private static boolean isAdmin(String sessionId) {
        Session session = sessions.get(sessionId);
        return session != null && "admin".equals(session.role);
    }
    
    private static boolean isStudent(String sessionId) {
        Session session = sessions.get(sessionId);
        return session != null && "student".equals(session.role);
    }
    
    private static void sendResponse(HttpExchange exchange, String response) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, response.getBytes("UTF-8").length);
        OutputStream os = exchange.getResponseBody();
        os.write(response.getBytes("UTF-8"));
        os.close();
    }
    
    private static void sendResponseWithCookie(HttpExchange exchange, String response, String sessionId) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.getResponseHeaders().set("Set-Cookie", "sessionId=" + sessionId + "; Path=/; Max-Age=86400");
        exchange.sendResponseHeaders(200, response.getBytes("UTF-8").length);
        OutputStream os = exchange.getResponseBody();
        os.write(response.getBytes("UTF-8"));
        os.close();
    }
    
    private static Map<String, String> parseFormData(String formData) {
        Map<String, String> params = new HashMap<>();
        if (formData != null) {
            String[] pairs = formData.split("&");
            for (String pair : pairs) {
                String[] keyValue = pair.split("=");
                if (keyValue.length == 2) {
                    try {
                        params.put(URLDecoder.decode(keyValue[0], "UTF-8"), 
                                 URLDecoder.decode(keyValue[1], "UTF-8"));
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        }
        return params;
    }
    
    // ========================================
    // HTML PAGES
    // ========================================
    
    private static String getLoginPage() {
        return "<!DOCTYPE html><html><head><title>Login - Fee Management</title>" +
            "<style>" +
            "* { margin: 0; padding: 0; box-sizing: border-box; }" +
            "body { font-family: Arial, sans-serif; background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); " +
            "min-height: 100vh; display: flex; justify-content: center; align-items: center; }" +
            ".container { background: white; border-radius: 10px; box-shadow: 0 10px 40px rgba(0,0,0,0.2); " +
            "width: 90%; max-width: 400px; padding: 40px; }" +
            "h2 { text-align: center; color: #333; margin-bottom: 30px; }" +
            ".role-selector { display: flex; gap: 20px; margin-bottom: 30px; }" +
            ".role-option { flex: 1; padding: 20px; border: 2px solid #ddd; border-radius: 8px; " +
            "text-align: center; cursor: pointer; transition: all 0.3s; }" +
            ".role-option:hover { border-color: #667eea; }" +
            ".role-option.active { background: #667eea; color: white; border-color: #667eea; }" +
            ".form-group { margin-bottom: 20px; }" +
            ".form-group label { display: block; margin-bottom: 8px; font-weight: 600; color: #333; }" +
            ".form-group input { width: 100%; padding: 12px; border: 1px solid #ddd; border-radius: 5px; font-size: 14px; }" +
            ".btn { width: 100%; padding: 12px; background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); " +
            "color: white; border: none; border-radius: 5px; font-size: 16px; cursor: pointer; }" +
            ".btn:hover { opacity: 0.9; }" +
            "</style>" +
            "</head><body>" +
            "<div class='container'>" +
            "<h2>Student Fee Management System</h2>" +
            "<form method='POST' action='/login'>" +
            "<div class='role-selector'>" +
            "<div class='role-option active' onclick='selectRole(\"admin\", this)'>" +
            "<div>Admin</div></div>" +
            "<div class='role-option' onclick='selectRole(\"student\", this)'>" +
            "<div>Student</div></div>" +
            "</div>" +
            "<input type='hidden' name='role' id='roleInput' value='admin'>" +
            "<div class='form-group'><label>Username</label><input type='text' name='username' required></div>" +
            "<div class='form-group'><label>Password</label><input type='password' name='password' required></div>" +
            "<button type='submit' class='btn'>Login</button>" +
            "</form></div>" +
            "<script>" +
            "function selectRole(role, element) {" +
            "document.querySelectorAll('.role-option').forEach(el => el.classList.remove('active'));" +
            "element.classList.add('active');" +
            "document.getElementById('roleInput').value = role;" +
            "}" +
            "</script>" +
            "</body></html>";
    }
    
    private static String getAdminDashboard(String username, String sessionId, String activeSection) {
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><title>Admin Dashboard</title>");
        html.append("<style>");
        html.append("* { margin: 0; padding: 0; box-sizing: border-box; }");
        html.append("body { font-family: Arial, sans-serif; background: #f5f5f5; }");
        html.append(".header { background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; padding: 20px; display: flex; justify-content: space-between; align-items: center; }");
        html.append(".nav { background: white; padding: 15px 30px; box-shadow: 0 2px 5px rgba(0,0,0,0.1); display: flex; gap: 20px; }");
        html.append(".nav a { text-decoration: none; color: #333; padding: 10px 20px; border-radius: 5px; transition: all 0.3s; }");
        html.append(".nav a.active, .nav a:hover { background: #667eea; color: white; }");
        html.append(".container { max-width: 1200px; margin: 30px auto; padding: 0 20px; }");
        html.append(".card { background: white; border-radius: 10px; padding: 30px; margin-bottom: 20px; box-shadow: 0 2px 10px rgba(0,0,0,0.1); }");
        html.append("table { width: 100%; border-collapse: collapse; margin-top: 20px; }");
        html.append("th, td { padding: 12px; text-align: left; border-bottom: 1px solid #ddd; }");
        html.append("th { background: #f8f9fa; font-weight: 600; }");
        html.append(".form-group { margin-bottom: 20px; }");
        html.append(".form-group label { display: block; margin-bottom: 8px; font-weight: 600; color: #333; }");
        html.append(".form-group input, .form-group select { width: 100%; padding: 10px; border: 1px solid #ddd; border-radius: 5px; }");
        html.append(".btn { padding: 10px 20px; background: #667eea; color: white; border: none; border-radius: 5px; cursor: pointer; }");
        html.append(".btn:hover { opacity: 0.9; }");
        html.append(".btn-danger { background: #dc3545; }");
        html.append(".btn-success { background: #28a745; }");
        html.append(".stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(250px, 1fr)); gap: 20px; margin-bottom: 30px; }");
        html.append(".stat-card { background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; padding: 25px; border-radius: 10px; }");
        html.append(".stat-value { font-size: 32px; font-weight: bold; margin-top: 10px; }");
        html.append("</style></head><body>");
        html.append("<div class='header'><h1>Admin Dashboard</h1><div>Welcome, ").append(username).append(" | <a href='/logout' style='color:white;'>Logout</a></div></div>");
        html.append("<div class='nav'>");
        html.append("<a href='/admin/dashboard?section=viewStudents' class='").append("viewStudents".equals(activeSection) ? "active" : "").append("'>View Students</a>");
        html.append("<a href='/admin/dashboard?section=addStudent' class='").append("addStudent".equals(activeSection) ? "active" : "").append("'>Add Student</a>");
        html.append("<a href='/admin/dashboard?section=pendingFees' class='").append("pendingFees".equals(activeSection) ? "active" : "").append("'>Pending Fees</a>");
        html.append("</div>");
        html.append("<div class='container'>");
        
        if ("viewStudents".equals(activeSection)) {
            html.append("<div class='card'><h2>All Students</h2>");
            html.append("<table><tr><th>ID</th><th>Name</th><th>Email</th><th>Phone</th><th>Course</th><th>Total Fee</th><th>Paid</th><th>Pending</th></tr>");
            for (Student s : students.values()) {
                html.append("<tr><td>").append(s.id).append("</td><td>").append(s.name).append("</td><td>").append(s.email)
                    .append("</td><td>").append(s.phone).append("</td><td>").append(s.course).append("</td><td>₹")
                    .append(s.totalFee).append("</td><td>₹").append(s.paidFee).append("</td><td>₹").append(s.pendingFee).append("</td></tr>");
            }
            html.append("</table></div>");
        } else if ("addStudent".equals(activeSection)) {
            html.append("<div class='card'><h2>Add New Student</h2>");
            html.append("<form method='POST' action='/admin/addstudent'>");
            html.append("<div class='form-group'><label>Name</label><input type='text' name='name' required></div>");
            html.append("<div class='form-group'><label>Email</label><input type='email' name='email' required></div>");
            html.append("<div class='form-group'><label>Phone</label><input type='tel' name='phone' required></div>");
            html.append("<div class='form-group'><label>Course</label><input type='text' name='course' required></div>");
            html.append("<div class='form-group'><label>Username</label><input type='text' name='username' required></div>");
            html.append("<div class='form-group'><label>Password</label><input type='password' name='password' required></div>");
            html.append("<div class='form-group'><label>Total Fee</label><input type='number' name='totalFee' required></div>");
            html.append("<button type='submit' class='btn'>Add Student</button>");
            html.append("</form></div>");
        } else if ("pendingFees".equals(activeSection)) {
            html.append("<div class='card'><h2>Students with Pending Fees</h2>");
            html.append("<table><tr><th>ID</th><th>Name</th><th>Pending Amount</th><th>Email</th><th>Phone</th><th>Actions</th></tr>");
            for (Student s : students.values()) {
                if (s.pendingFee > 0) {
                    html.append("<tr><td>").append(s.id).append("</td><td>").append(s.name).append("</td><td>₹")
                        .append(s.pendingFee).append("</td><td>").append(s.email).append("</td><td>").append(s.phone)
                        .append("</td><td>");
                    html.append("<form method='POST' action='/admin/sendreminder' style='display:inline;'>");
                    html.append("<input type='hidden' name='studentUsername' value='").append(s.username).append("'>");
                    html.append("<button type='submit' name='reminderType' value='email' class='btn btn-success'>Email</button> ");
                    html.append("<button type='submit' name='reminderType' value='sms' class='btn btn-success'>SMS</button>");
                    html.append("</form>");
                    html.append("</td></tr>");
                }
            }
            html.append("</table></div>");
        }
        
        html.append("</div></body></html>");
        return html.toString();
    }
    
    private static String getStudentDashboard(String username, String sessionId, String activeSection) {
        Student student = students.get(username);
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><title>Student Dashboard</title>");
        html.append("<style>");
        html.append("* { margin: 0; padding: 0; box-sizing: border-box; }");
        html.append("body { font-family: Arial, sans-serif; background: #f5f5f5; }");
        html.append(".header { background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; padding: 20px; display: flex; justify-content: space-between; align-items: center; }");
        html.append(".nav { background: white; padding: 15px 30px; box-shadow: 0 2px 5px rgba(0,0,0,0.1); display: flex; gap: 20px; }");
        html.append(".nav a { text-decoration: none; color: #333; padding: 10px 20px; border-radius: 5px; transition: all 0.3s; }");
        html.append(".nav a.active, .nav a:hover { background: #667eea; color: white; }");
        html.append(".container { max-width: 1200px; margin: 30px auto; padding: 0 20px; }");
        html.append(".card { background: white; border-radius: 10px; padding: 30px; margin-bottom: 20px; box-shadow: 0 2px 10px rgba(0,0,0,0.1); }");
        html.append("table { width: 100%; border-collapse: collapse; margin-top: 20px; }");
        html.append("th, td { padding: 12px; text-align: left; border-bottom: 1px solid #ddd; }");
        html.append("th { background: #f8f9fa; font-weight: 600; }");
        html.append(".form-group { margin-bottom: 20px; }");
        html.append(".form-group label { display: block; margin-bottom: 8px; font-weight: 600; color: #333; }");
        html.append(".form-group input { width: 100%; padding: 10px; border: 1px solid #ddd; border-radius: 5px; }");
        html.append(".btn { padding: 10px 20px; background: #667eea; color: white; border: none; border-radius: 5px; cursor: pointer; }");
        html.append(".btn:hover { opacity: 0.9; }");
        html.append(".captcha-box { display: flex; align-items: center; gap: 10px; }");
        html.append(".captcha-display { background: #f0f0f0; padding: 10px 20px; border: 2px dashed #667eea; border-radius: 5px; font-size: 24px; font-weight: bold; letter-spacing: 5px; }");
        html.append(".fee-summary { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 20px; margin-bottom: 30px; }");
        html.append(".fee-card { background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; padding: 20px; border-radius: 10px; }");
        html.append(".fee-label { font-size: 14px; opacity: 0.9; }");
        html.append(".fee-value { font-size: 28px; font-weight: bold; margin-top: 10px; }");
        html.append("</style></head><body>");
        html.append("<div class='header'><h1>Student Dashboard</h1><div>Welcome, ").append(student.name).append(" | <a href='/logout' style='color:white;'>Logout</a></div></div>");
        html.append("<div class='nav'>");
        html.append("<a href='/student/dashboard?section=payFee' class='").append("payFee".equals(activeSection) ? "active" : "").append("'>Pay Fee</a>");
        html.append("<a href='/student/dashboard?section=viewReceipts' class='").append("viewReceipts".equals(activeSection) ? "active" : "").append("'>View Receipts</a>");
        html.append("<a href='/student/dashboard?section=editProfile' class='").append("editProfile".equals(activeSection) ? "active" : "").append("'>Edit Profile</a>");
        html.append("</div>");
        html.append("<div class='container'>");
        
        if ("payFee".equals(activeSection)) {
            html.append("<div class='fee-summary'>");
            html.append("<div class='fee-card'><div class='fee-label'>Total Fee</div><div class='fee-value'>₹").append(student.totalFee).append("</div></div>");
            html.append("<div class='fee-card'><div class='fee-label'>Paid Amount</div><div class='fee-value'>₹").append(student.paidFee).append("</div></div>");
            html.append("<div class='fee-card'><div class='fee-label'>Pending Amount</div><div class='fee-value'>₹").append(student.pendingFee).append("</div></div>");
            html.append("</div>");
            
            html.append("<div class='card'><h2>Make Payment</h2>");
            html.append("<form method='POST' action='/student/payfee' onsubmit='return validatePayment()'>");
            html.append("<div class='form-group'><label>Amount</label><input type='number' name='amount' id='amount' step='0.01' required></div>");
            html.append("<div class='form-group'><label>UPI ID (e.g., yourname@upi)</label><input type='text' name='upiId' required></div>");
            html.append("<div class='form-group'><label>Phone Number (10 digits)</label><input type='text' name='phoneNumber' maxlength='10' required></div>");
            html.append("<div class='form-group'><label>Enter Captcha</label>");
            html.append("<div class='captcha-box'>");
            html.append("<div class='captcha-display' id='captchaDisplay'>Loading...</div>");
            html.append("<button type='button' class='btn' onclick='refreshCaptcha()'>Refresh</button>");
            html.append("</div>");
            html.append("<input type='text' name='captcha' id='captchaInput' placeholder='Enter captcha' required style='margin-top:10px;'>");
            html.append("</div>");
            html.append("<button type='submit' class='btn'>Submit Payment</button>");
            html.append("</form></div>");
            html.append("<script>");
            html.append("function refreshCaptcha() {");
            html.append("  fetch('/student/generatecaptcha').then(r => r.json()).then(data => {");
            html.append("    if(data.success) document.getElementById('captchaDisplay').textContent = data.captcha;");
            html.append("  });");
            html.append("}");
            html.append("function validatePayment() {");
            html.append("  var amount = parseFloat(document.getElementById('amount').value);");
            html.append("  if(amount > ").append(student.pendingFee).append(") {");
            html.append("    alert('Amount cannot exceed pending fee of ₹").append(student.pendingFee).append("');");
            html.append("    return false;");
            html.append("  }");
            html.append("  return true;");
            html.append("}");
            html.append("refreshCaptcha();");
            html.append("</script>");
        } else if ("viewReceipts".equals(activeSection)) {
            html.append("<div class='card'><h2>Payment History</h2>");
            if (student.payments.isEmpty()) {
                html.append("<p>No payments made yet.</p>");
            } else {
                html.append("<table><tr><th>Receipt No</th><th>Date</th><th>Amount</th><th>UPI ID</th><th>Phone</th><th>Action</th></tr>");
                SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy HH:mm");
                for (Payment p : student.payments) {
                    html.append("<tr><td>").append(p.receiptNo).append("</td><td>").append(sdf.format(p.paymentDate))
                        .append("</td><td>₹").append(p.amount).append("</td><td>").append(p.upiId)
                        .append("</td><td>").append(p.phoneNumber).append("</td><td>");
                    html.append("<a href='/student/downloadreceipt?receiptNo=").append(p.receiptNo)
                        .append("' target='_blank' class='btn'>Download</a>");
                    html.append("</td></tr>");
                }
                html.append("</table>");
            }
            html.append("</div>");
        } else if ("editProfile".equals(activeSection)) {
            html.append("<div class='card'><h2>Edit Profile</h2>");
            html.append("<form method='POST' action='/student/updateprofile'>");
            html.append("<div class='form-group'><label>Name</label><input type='text' name='name' value='").append(student.name).append("' required></div>");
            html.append("<div class='form-group'><label>Email</label><input type='email' name='email' value='").append(student.email).append("' required></div>");
            html.append("<div class='form-group'><label>Phone</label><input type='tel' name='phone' value='").append(student.phone).append("' required></div>");
            html.append("<div class='form-group'><label>Course</label><input type='text' name='course' value='").append(student.course).append("' required></div>");
            html.append("<button type='submit' class='btn'>Update Profile</button>");
            html.append("</form></div>");
        }
        
        html.append("</div></body></html>");
        return html.toString();
    }
    
    private static String generateReceipt(Student student, Payment payment) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy HH:mm:ss");
        return "<!DOCTYPE html><html><head><title>Payment Receipt</title>" +
            "<style>" +
            "body { font-family: Arial, sans-serif; margin: 40px; background: #f5f5f5; }" +
            ".receipt { max-width: 600px; margin: 0 auto; background: white; padding: 40px; border: 2px solid #333; }" +
            ".header { text-align: center; border-bottom: 2px solid #333; padding-bottom: 20px; margin-bottom: 30px; }" +
            ".header h1 { margin: 0; color: #333; font-size: 20px; }" +
            ".header p { margin: 5px 0; color: #666; font-size: 14px; }" +
            ".row { display: flex; justify-content: space-between; margin: 15px 0; padding: 10px; background: #f9f9f9; }" +
            ".label { font-weight: bold; color: #333; }" +
            ".value { color: #666; }" +
            ".total { margin-top: 30px; padding: 20px; background: #667eea; color: white; text-align: center; font-size: 24px; font-weight: bold; }" +
            ".footer { margin-top: 30px; text-align: center; color: #666; font-size: 12px; border-top: 1px solid #ddd; padding-top: 20px; }" +
            "@media print { body { margin: 0; } .no-print { display: none; } }" +
            "</style>" +
            "</head><body>" +
            "<div class='receipt'>" +
            "<div class='header'>" +
            "<h1>M.KUMARASAMY COLLEGE OF ENGINEERING, KARUR</h1>" +
            "<p style='font-size: 18px; font-weight: bold; margin-top: 10px;'>FEE RECEIPT</p>" +
            "</div>" +
            "<div class='row'><span class='label'>Receipt No:</span><span class='value'>" + payment.receiptNo + "</span></div>" +
            "<div class='row'><span class='label'>Date & Time:</span><span class='value'>" + sdf.format(payment.paymentDate) + "</span></div>" +
            "<div class='row'><span class='label'>Student ID:</span><span class='value'>" + student.id + "</span></div>" +
            "<div class='row'><span class='label'>Student Name:</span><span class='value'>" + student.name + "</span></div>" +
            "<div class='row'><span class='label'>Course:</span><span class='value'>" + student.course + "</span></div>" +
            "<div class='row'><span class='label'>Email:</span><span class='value'>" + student.email + "</span></div>" +
            "<div class='row'><span class='label'>Phone:</span><span class='value'>" + payment.phoneNumber + "</span></div>" +
            "<div class='row'><span class='label'>UPI ID:</span><span class='value'>" + payment.upiId + "</span></div>" +
            "<div class='total'>Amount Paid: ₹" + payment.amount + "</div>" +
            "<div class='footer'>" +
            "<p>This is a computer-generated receipt and does not require a signature.</p>" +
            "<p>For any queries, please contact the administration.</p>" +
            "</div>" +
            "<div class='no-print' style='text-align:center; margin-top:20px;'>" +
            "<button onclick='window.print()' style='padding:10px 30px; background:#667eea; color:white; border:none; border-radius:5px; cursor:pointer; font-size:16px;'>Print Receipt</button>" +
            "</div>" +
            "</div>" +
            "</body></html>";
    }
}