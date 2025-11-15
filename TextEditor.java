import javax.swing.*;
import javax.swing.text.*;
import javax.swing.undo.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.*;
import java.util.ArrayList;
import java.util.List;
// Custom Stack Implementation
class CustomStack<T> {
    private ArrayList<T> list = new ArrayList<>();

    public void push(T item) {
        list.add(item);
    }

    public T pop() {
        if (isEmpty()) {
            return null;
        }
        return list.remove(list.size() - 1);
    }

    public boolean isEmpty() {
        return list.isEmpty();
    }

    public T peek() {
        if (isEmpty()) {
            return null; // or throw an exception
        }
        return list.get(list.size() - 1);
    }

    public void clear() {
        list.clear();
    }
}

// Text Editor Class
public class TextEditor {
    private JFrame frame;
    private JTextPane textArea;
    private CustomStack<String> undoStack;
    private CustomStack<String> redoStack;
    String lastText;
    private StyledDocument doc;
    private UndoManager undoManager;

    abstract class Expression {
        public abstract Expression differentiate(String var);
        public abstract String toString();
    }

    // Expression classes (as before)
    class Constant extends Expression {
        public double value;

        public Constant(double value) {
            this.value = value;
        }

        @Override
        public Expression differentiate(String var) {
            return new Constant(0);
        }

        @Override
        public String toString() {
            return String.valueOf(value);
        }
    }

    class Variable extends Expression {
        private String name;

        public Variable(String name) {
            this.name = name;
        }

        @Override
        public Expression differentiate(String var) {
            if (this.name.equals(var)) {
                return new Constant(1);
            } else {
                return new Constant(0);
            }
        }

        @Override
        public String toString() {
            return name;
        }
    }

    class Sum extends Expression {
        private Expression left, right;

        public Sum(Expression left, Expression right) {
            this.left = left;
            this.right = right;
        }

        @Override
        public Expression differentiate(String var) {
            return new Sum(left.differentiate(var), right.differentiate(var));
        }

        @Override
        public String toString() {
            return "(" + left + " + " + right + ")";
        }
    }

    class Product extends Expression {
        private Expression left, right;

        public Product(Expression left, Expression right) {
            this.left = left;
            this.right = right;
        }

        @Override
        public Expression differentiate(String var) {
            return new Sum(
                    new Product(left.differentiate(var), right),
                    new Product(left, right.differentiate(var))
            );
        }

        @Override
        public String toString() {
            return "(" + left + " * " + right + ")";
        }
    }

    class Power extends Expression {
        private Expression base;
        private Constant exponent;

        public Power(Expression base, Constant exponent) {
            this.base = base;
            this.exponent = exponent;
        }

        @Override
        public Expression differentiate(String var) {
            return new Product(
                    new Product(exponent, new Power(base, new Constant(exponent.value - 1))),
                    base.differentiate(var)
            );
        }

        @Override
        public String toString() {
            return "(" + base + "^" + exponent + ")";
        }
    }

    // Token class
    class Token {
        enum Type {NUMBER, VARIABLE, OPERATOR, LEFT_PAREN, RIGHT_PAREN}

        final Type type;
        final String value;

        Token(Type type, String value) {
            this.type = type;
            this.value = value;
        }

        @Override
        public String toString() {
            return value;
        }
    }

    // Lexer to tokenize the input string
    class Lexer {
        private final String input;
        private int pos = 0;

        Lexer(String input) {
            this.input = input;
        }

        List<Token> tokenize() {
            List<Token> tokens = new ArrayList<>();
            while (pos < input.length()) {
                char current = input.charAt(pos);
                if (Character.isDigit(current) || current == '.') {
                    tokens.add(new Token(Token.Type.NUMBER, readNumber()));
                } else if (Character.isLetter(current)) {
                    tokens.add(new Token(Token.Type.VARIABLE, readVariable()));
                } else if (current == '+' || current == '-' || current == '*' || current == '/' || current == '^') {
                    tokens.add(new Token(Token.Type.OPERATOR, String.valueOf(current)));
                    pos++;
                } else if (current == '(') {
                    tokens.add(new Token(Token.Type.LEFT_PAREN, String.valueOf(current)));
                    pos++;
                } else if (current == ')') {
                    tokens.add(new Token(Token.Type.RIGHT_PAREN, String.valueOf(current)));
                    pos++;
                } else {
                    pos++; // Skip any whitespace or unknown characters
                }
            }
            return tokens;
        }

        private String readNumber() {
            StringBuilder sb = new StringBuilder();
            while (pos < input.length() && (Character.isDigit(input.charAt(pos)) || input.charAt(pos) == '.')) {
                sb.append(input.charAt(pos++));
            }
            return sb.toString();
        }

        private String readVariable() {
            StringBuilder sb = new StringBuilder();
            while (pos < input.length() && Character.isLetter(input.charAt(pos))) {
                sb.append(input.charAt(pos++));
            }
            return sb.toString();
        }
    }

    // Parser for mathematical expressions
    class Parser {
        private final List<Token> tokens;
        private int pos = 0;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        Expression parse() {
            return parseExpression();
        }

        private Expression parseExpression() {
            Expression result = parseTerm();
            while (pos < tokens.size() && (tokens.get(pos).value.equals("+") || tokens.get(pos).value.equals("-"))) {
                String operator = tokens.get(pos++).value;
                Expression right = parseTerm();
                if (operator.equals("+")) {
                    result = new Sum(result, right);
                } else if (operator.equals("-")) {
                    result = new Sum(result, new Product(new Constant(-1), right));
                }
            }
            return result;
        }

        private Expression parseTerm() {
            Expression result = parseFactor();
            while (pos < tokens.size() && (tokens.get(pos).value.equals("*") || tokens.get(pos).value.equals("/"))) {
                String operator = tokens.get(pos++).value;
                Expression right = parseFactor();
                if (operator.equals("*")) {
                    result = new Product(result, right);
                } else if (operator.equals("/")) {
                    result = new Product(result, new Power(right, new Constant(-1)));
                }
            }
            return result;
        }

        private Expression parseFactor() {
            Expression result = parsePrimary();
            while (pos < tokens.size() && tokens.get(pos).value.equals("^")) {
                pos++;
                Expression exponent = parsePrimary();
                if (exponent instanceof Constant) {
                    result = new Power(result, (Constant) exponent);
                } else {
                    throw new IllegalArgumentException("Exponent must be a constant");
                }
            }
            return result;
        }

        private Expression parsePrimary() {
            Token token = tokens.get(pos++);
            switch (token.type) {
                case NUMBER:
                    return new Constant(Double.parseDouble(token.value));
                case VARIABLE:
                    return new Variable(token.value);
                case LEFT_PAREN:
                    Expression expression = parseExpression();
                    if (tokens.get(pos).type != Token.Type.RIGHT_PAREN) {
                        throw new IllegalArgumentException("Missing closing parenthesis");
                    }
                    pos++;
                    return expression;
                default:
                    throw new IllegalArgumentException("Unexpected token: " + token.value);
            }
        }
    }

    static class CharStack {
        private char[] arr;
        private int top;
        private int capacity;

        CharStack(int size) {
            arr = new char[size];
            capacity = size;
            top = -1;
        }

        public void push(char x) {
            if (isFull()) {
                System.out.println("Stack Overflow");
                System.exit(1);
            }
            arr[++top] = x;
        }

        public char pop() {
            if (isEmpty()) {
                System.out.println("Stack Underflow");
                System.exit(1);
            }
            return arr[top--];
        }

        public char peek() {
            if (!isEmpty()) {
                return arr[top];
            } else {
                System.exit(1);
            }
            return '\0';
        }

        public boolean isEmpty() {
            return top == -1;
        }

        public boolean isFull() {
            return top == capacity - 1;
        }
    }

    // Custom stack implementation for integers (operands)
    static class IntStack {
        private int[] arr;
        private int top;
        private int capacity;

        IntStack(int size) {
            arr = new int[size];
            capacity = size;
            top = -1;
        }

        public void push(int x) {
            if (isFull()) {
                System.out.println("Stack Overflow");
                System.exit(1);
            }
            arr[++top] = x;
        }

        public int pop() {
            if (isEmpty()) {
                System.out.println("Stack Underflow");
                System.exit(1);
            }
            return arr[top--];
        }

        public int peek() {
            if (!isEmpty()) {
                return arr[top];
            } else {
                System.exit(1);
            }
            return -1;
        }

        public boolean isEmpty() {
            return top == -1;
        }

        public boolean isFull() {
            return top == capacity - 1;
        }
    }

    // Function to return the precedence of operators
    public static int precedence(char op) {
        switch (op) {
            case '+':
            case '-':
                return 1;
            case '*':
            case '/':
                return 2;
            case '^':
                return 3;
        }
        return -1;
    }

    // Function to convert infix expression to postfix expression
    public static String infixToPostfix(String expression) {
        StringBuilder result = new StringBuilder();
        CharStack stack = new CharStack(expression.length());

        for (int i = 0; i < expression.length(); i++) {
            char c = expression.charAt(i);

            // If the character is an operand, add it to the result
            if (Character.isDigit(c)) {
                result.append(c);
            }
            // If the character is '(', push it to the stack
            else if (c == '(') {
                stack.push(c);
            }
            // If the character is ')', pop and add to the result until '(' is encountered
            else if (c == ')') {
                while (!stack.isEmpty() && stack.peek() != '(') {
                    result.append(stack.pop());
                }
                stack.pop(); // remove '('
            }
            // If the character is an operator
            else {
                while (!stack.isEmpty() && precedence(stack.peek()) >= precedence(c)) {
                    result.append(stack.pop());
                }
                stack.push(c);
            }
        }

        // Pop all the operators from the stack
        while (!stack.isEmpty()) {
            result.append(stack.pop());
        }

        return result.toString();
    }

    // Function to evaluate a postfix expression
    public static int evaluatePostfix(String expression) {
        IntStack stack = new IntStack(expression.length());

        for (int i = 0; i < expression.length(); i++) {
            char c = expression.charAt(i);

            // If the character is a digit, push it to the stack
            if (Character.isDigit(c)) {
                stack.push(c - '0');
            }
            // If the character is an operator, pop two elements from the stack, perform the operation, and push the result back to the stack
            else {
                int val1 = stack.pop();
                int val2 = stack.pop();

                switch (c) {
                    case '+':
                        stack.push(val2 + val1);
                        break;
                    case '-':
                        stack.push(val2 - val1);
                        break;
                    case '*':
                        stack.push(val2 * val1);
                        break;
                    case '/':
                        stack.push(val2 / val1);
                        break;

                }
            }
        }

        return stack.pop();
    }

    private void derivative() {
        String selectedText = textArea.getSelectedText();

        if (selectedText == null || selectedText.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "No text selected", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            Lexer lexer = new Lexer(selectedText);
            List<Token> tokens = lexer.tokenize();

            Parser parser = new Parser(tokens);
            Expression expr = parser.parse();
            Expression derivate = expr.differentiate("x");

            // Replace the selected text with the result
            textArea.replaceSelection(String.valueOf(derivate));
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, "Invalid Expression", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void evaluateAndReplace() {
        String selectedText = textArea.getSelectedText();

        if (selectedText == null || selectedText.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "No text selected", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            // Evaluate the selected expression
            String postfixExpression = infixToPostfix(selectedText);
            int result = evaluatePostfix(postfixExpression);

            // Replace the selected text with the result
            textArea.replaceSelection(String.valueOf(result));
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, "Invalid Expression", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public TextEditor() {
        // Initialize custom stacks
        undoStack = new CustomStack<>();
        redoStack = new CustomStack<>();
        lastText = "";

        // Create the frame
        frame = new JFrame("Custom Text Editor");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(800, 600);

        // Create the text area and document
        textArea = new JTextPane();
        doc = textArea.getStyledDocument();
        JScrollPane scrollPane = new JScrollPane(textArea);
        frame.add(scrollPane);

        // Initialize the UndoManager
        undoManager = new UndoManager();
        textArea.getDocument().addUndoableEditListener(e -> undoManager.addEdit(e.getEdit()));

        // Create the menu bar
        JMenuBar menuBar = createMenuBar();
        frame.setJMenuBar(menuBar);

        // Display the frame
        frame.setVisible(true);
    }

    private JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();

        // File menu
        JMenu fileMenu = new JMenu("File");
        JMenuItem newFile = new JMenuItem("New");
        JMenuItem openFile = new JMenuItem("Open");
        JMenuItem saveFile = new JMenuItem("Save");
        JMenuItem exit = new JMenuItem("Exit");

        newFile.addActionListener(e -> newFile());
        openFile.addActionListener(e -> openFile());
        saveFile.addActionListener(e -> saveFile());
        exit.addActionListener(e -> frame.dispose());

        fileMenu.add(newFile);
        fileMenu.add(openFile);
        fileMenu.add(saveFile);
        fileMenu.addSeparator();
        fileMenu.add(exit);

        menuBar.add(fileMenu);

        // Edit menu
        JMenu editMenu = new JMenu("Edit");

        //Derivative menu
        JMenuItem derivativeMenuItem = new JMenuItem("Derivative");
        derivativeMenuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_D, ActionEvent.CTRL_MASK));
        derivativeMenuItem.addActionListener(e -> derivative());
        editMenu.add(derivativeMenuItem);

        //Arithmetic menu
        JMenuItem evalMenuItem = new JMenuItem("Evaluate Expression");
        evalMenuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_E, ActionEvent.CTRL_MASK));
        evalMenuItem.addActionListener(e -> evaluateAndReplace());
        editMenu.add(evalMenuItem);

        // Undo menu item
        JMenuItem undoMenuItem = new JMenuItem("Undo");
        undoMenuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Z, ActionEvent.CTRL_MASK));
        undoMenuItem.addActionListener(e -> undo());
        editMenu.add(undoMenuItem);

        // Redo menu item
        JMenuItem redoMenuItem = new JMenuItem("Redo");
        redoMenuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Y, ActionEvent.CTRL_MASK));
        redoMenuItem.addActionListener(e -> redo());
        editMenu.add(redoMenuItem);

        editMenu.addSeparator();

        // Cut menu item
        JMenuItem cutMenuItem = new JMenuItem("Cut");
        cutMenuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_X, ActionEvent.CTRL_MASK));
        cutMenuItem.addActionListener(e -> cut());
        editMenu.add(cutMenuItem);

        // Copy menu item
        JMenuItem copyMenuItem = new JMenuItem("Copy");
        copyMenuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_C, ActionEvent.CTRL_MASK));
        copyMenuItem.addActionListener(e -> copy());
        editMenu.add(copyMenuItem);

        // Paste menu item
        JMenuItem pasteMenuItem = new JMenuItem("Paste");
        pasteMenuItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_V, ActionEvent.CTRL_MASK));
        pasteMenuItem.addActionListener(e -> paste());
        editMenu.add(pasteMenuItem);

        editMenu.addSeparator();

        // Font size menu
        JMenu fontSizeMenu = new JMenu("Font Size");
        for (int size : new int[]{10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30}) {
            JMenuItem fontSizeItem = new JMenuItem(String.valueOf(size));
            fontSizeItem.addActionListener(e -> setFontSize(size));
            fontSizeMenu.add(fontSizeItem);
        }
        editMenu.add(fontSizeMenu);

        // Font color menu
        JMenu colorMenu = new JMenu("Font Color");
        JMenuItem blackColor = new JMenuItem("Black");
        JMenuItem redColor = new JMenuItem("Red");
        JMenuItem blueColor = new JMenuItem("Blue");
        JMenuItem greenColor = new JMenuItem("Green");
        JMenuItem yellowColor = new JMenuItem("Yellow");
        blackColor.addActionListener(e -> setFontColor(Color.BLACK));
        redColor.addActionListener(e -> setFontColor(Color.RED));
        blueColor.addActionListener(e -> setFontColor(Color.BLUE));
        greenColor.addActionListener(e -> setFontColor(Color.GREEN));
        yellowColor.addActionListener(e -> setFontColor(Color.YELLOW));
        colorMenu.add(blackColor);
        colorMenu.add(redColor);
        colorMenu.add(blueColor);
        colorMenu.add(greenColor);
        colorMenu.add(yellowColor);
        editMenu.add(colorMenu);

        // Bold menu item
        JMenuItem boldMenuItem = new JMenuItem("Bold");
        boldMenuItem.addActionListener(e -> setBold());
        editMenu.add(boldMenuItem);

        // Italic menu item
        JMenuItem italicMenuItem = new JMenuItem("Italic");
        italicMenuItem.addActionListener(e -> setItalic());
        editMenu.add(italicMenuItem);

        menuBar.add(editMenu);

        return menuBar;
    }

    private void setFontSize(int size) {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setFontSize(attrs, size);
        doc.setCharacterAttributes(textArea.getSelectionStart(), textArea.getSelectionEnd() - textArea.getSelectionStart(), attrs, false);
    }

    private void setFontColor(Color color) {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, color);
        doc.setCharacterAttributes(textArea.getSelectionStart(), textArea.getSelectionEnd() - textArea.getSelectionStart(), attrs, false);
    }

    private void setBold() {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setBold(attrs, !StyleConstants.isBold(attrs));
        doc.setCharacterAttributes(textArea.getSelectionStart(), textArea.getSelectionEnd() - textArea.getSelectionStart(), attrs, false);
    }

    private void setItalic() {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setItalic(attrs, !StyleConstants.isItalic(attrs));
        doc.setCharacterAttributes(textArea.getSelectionStart(), textArea.getSelectionEnd() - textArea.getSelectionStart(), attrs, false);
    }

    private void undo() {
        if (undoManager.canUndo()) {
            undoManager.undo();
        }
    }

    private void redo() {
        if (undoManager.canRedo()) {
            undoManager.redo();
        }
    }

    private void cut() {
        undoStack.push(textArea.getText());
        textArea.cut();
    }

    private void copy() {
        textArea.copy();
    }

    private void paste() {
        undoStack.push(textArea.getText());
        textArea.paste();
    }

    // Create new file
    private void newFile() {
        undoStack.push(textArea.getText());
        textArea.setText("");
    }

    // Open file
    private void openFile() {
        JFileChooser fileChooser = new JFileChooser();
        int option = fileChooser.showOpenDialog(frame);
        if (option == JFileChooser.APPROVE_OPTION) {
            try {
                textArea.read(new FileReader(fileChooser.getSelectedFile().getPath()), null);
                undoStack.clear();
                redoStack.clear();
                lastText = textArea.getText();
            } catch (IOException e) {
                JOptionPane.showMessageDialog(frame, "Could not open file", "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    // Save file
    private void saveFile() {
        JFileChooser fileChooser = new JFileChooser();
        int option = fileChooser.showSaveDialog(frame);
        if (option == JFileChooser.APPROVE_OPTION) {
            try {
                textArea.write(new FileWriter(fileChooser.getSelectedFile().getPath()));
            } catch (IOException e) {
                JOptionPane.showMessageDialog(frame, "Could not save file", "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(TextEditor::new);
    }
}