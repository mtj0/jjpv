package priv.mtj.jjpv;

import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.event.MouseInputAdapter;

public class SimpleMouseGestures extends MouseInputAdapter {

    private static final int MIN_STROKE_LENGTH = 15;

    private final Consumer<String> gestureListener;
    private final List<Point> path = new ArrayList<>();
    private boolean active = false;
    private int buttonMask;

    public SimpleMouseGestures(Consumer<String> gestureListener) {
        this.gestureListener = gestureListener;
        this.buttonMask = MouseEvent.BUTTON2_DOWN_MASK; // Default to middle click
    }

    public void setMouseButton(int buttonMask) {
        this.buttonMask = buttonMask;
    }

    @Override
    public void mousePressed(MouseEvent e) {
        if ((e.getModifiersEx() & buttonMask) == buttonMask) {
            active = true;
            path.clear();
            path.add(e.getPoint());
            e.consume();
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (active) {
            path.add(e.getPoint());
            e.consume();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (active) {
            active = false;
            path.add(e.getPoint());
            analyzeGesture();
            e.consume();
        }
    }

    private void analyzeGesture() {
        if (path.size() < 2)
            return;

        StringBuilder signature = new StringBuilder();

        Point start = path.get(0);
        char lastDir = ' ';

        // Simplify: look at significant movements relative to the last significant
        // point
        Point currStart = start;

        for (Point p : path) {
            int dx = p.x - currStart.x;
            int dy = p.y - currStart.y;

            if (Math.abs(dx) < MIN_STROKE_LENGTH && Math.abs(dy) < MIN_STROKE_LENGTH) {
                continue;
            }

            char dir;
            if (Math.abs(dx) > Math.abs(dy)) {
                dir = (dx > 0) ? 'R' : 'L';
            } else {
                dir = (dy > 0) ? 'D' : 'U';
            }

            if (dir != lastDir) {
                signature.append(dir);
                lastDir = dir;
                currStart = p; // Reset start point for next segment
            }
        }

        if (signature.length() > 0) {
            gestureListener.accept(signature.toString());
        }
    }
}
