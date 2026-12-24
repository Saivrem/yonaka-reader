package org.dustyroom.ui.components;

import lombok.Getter;
import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.animation.AnimationFrame;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.ui.loading.BufferedAnimation;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.Timer;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ImageComponent extends JComponent {
    private final Timer animationTimer = new Timer(10, _ -> animate());
    private final Timer refineTimer = new Timer(150, _ -> repaint());
    private final Point2D.Double zoomPosition = new Point2D.Double();
    private Point zoomAnchor;
    private PageSpread spread;
    private List<AnimatedPage> animations = List.of();
    private List<BufferedAnimation> players = List.of();
    private boolean animationPaused;
    @Getter
    private double scale = 1.0;
    @Getter
    private FitMode fitMode = FitMode.FIT_SCREEN;

    private FitMode pageFit = FitMode.FIT_SCREEN;

    public void restorePageFit() {
        fitMode = pageFit;
        if (pageFit == FitMode.ORIGINAL) {
            scale = 1.0;
        }
    }

    public ImageComponent() {
        refineTimer.setRepeats(false);
        addHierarchyListener(_ -> {
            if (isShowing()) {
                startAnimations();
            } else {
                refineTimer.stop();
                stopAnimations();
            }
        });
    }

    private void animate() {
        long now = System.nanoTime();
        boolean changed = false;
        boolean finished = true;
        for (BufferedAnimation player : players) {
            AnimationFrame previous = player.currentFrame();
            if (player.advance(now) != previous) {
                changed = true;
            }
            if (!player.finished(now)) {
                finished = false;
            }
        }

        if (finished) {
            animationTimer.stop();
        }
        if (changed) {
            repaint();
        }
    }

    private void startAnimations() {
        if (animationPaused || !players.isEmpty() || animations.isEmpty()) {
            return;
        }
        Logger logger = Logger.getLogger(ImageComponent.class.getName());
        players = animations
                .stream()
                .map(page -> new BufferedAnimation(page.getClip(), error -> logger.log(Level.WARNING, "Cannot play GIF", error)))
                .toList();

        animationTimer.start();
    }

    private void stopAnimations() {
        animationTimer.stop();
        players.forEach(BufferedAnimation::close);
        players = List.of();
    }

    public void setAnimationPaused(boolean paused) {
        animationPaused = paused;
        if (paused) {
            stopAnimations();
        } else if (isShowing()) {
            startAnimations();
        }
    }

    public void setAnimations(List<AnimatedPage> pages) {
        stopAnimations();
        animations = List.copyOf(pages);
        if (isShowing()) {
            startAnimations();
        }
        repaint();
    }

    @Override
    public void removeNotify() {
        stopAnimations();
        super.removeNotify();
    }

    public void setImageAndCenter(BufferedImage img, JScrollPane scrollPane) {
        setSpreadAndCenter(img == null ? null : PageSpread.single(img, PageShape.from(img)), scrollPane);
    }

    public ViewportState captureView(JScrollPane scrollPane) {
        Point position = scrollPane.getViewport().getViewPosition();
        return new ViewportState(fitMode, pageFit, scale, position.x, position.y, animations);
    }

    public void restoreView(ViewportState state, PageSpread spread, JScrollPane scrollPane) {
        fitMode = state.getFitMode();
        pageFit = state.getPageFit();
        scale = state.getScale();
        setSpreadAndCenter(spread, scrollPane);
        if (spread != null) {
            setViewportPosition(scrollPane.getViewport(), state.getX(), state.getY());
            setAnimations(state.getAnimations());
        }
    }

    public void setSpreadAndCenter(PageSpread spread, JScrollPane scrollPane) {
        stopAnimations();
        animations = List.of();
        animationPaused = false;
        this.spread = spread;
        refreshView();

        JViewport viewport = scrollPane.getViewport();
        // Finish layout before painting: no intermediate frame at x=0 or stale sidebar width.
        for (int pass = 0; pass < 3; pass++) {
            scrollPane.doLayout();
            viewport.doLayout();
            updateScale();
            sizeToViewport(viewport);
        }

        int centerX = Math.max(0, (getWidth() - viewport.getExtentSize().width) / 2);
        viewport.setViewPosition(new Point(centerX, 0));
        refineTimer.stop();
    }

    private void sizeToViewport(JViewport viewport) {
        Dimension preferred = getPreferredSize();
        setSize(Math.max(preferred.width, viewport.getWidth()),
                Math.max(preferred.height, viewport.getHeight()));
    }

    /** Swap preview pixels without interrupting an active zoom or scrolling to the top. */
    public void refineSpread(PageSpread replacement) {
        boolean resized = spread.getWidth() != replacement.getWidth() || spread.getHeight() != replacement.getHeight();
        spread = replacement;
        if (resized) {
            refreshView();
        } else {
            repaint();
        }
    }

    public void setFitMode(FitMode mode) {
        this.fitMode = mode;
        pageFit = mode;
        refreshView();
    }

    public void restoreView(FitMode mode, double zoom) {
        fitMode = mode;
        pageFit = mode == FitMode.ORIGINAL && zoom != 1.0 ? FitMode.FIT_SCREEN : mode;
        scale = zoom;
        refreshView();
    }

    private void refreshView() {
        zoomAnchor = null;
        updateScale();
        revalidate();
        repaint();
    }

    public void updateScale() {
        if (spread == null || fitMode == FitMode.ORIGINAL) {
            return;
        }

        Dimension parentSize = getParent() != null
                ? getParent().getSize()
                : Toolkit.getDefaultToolkit().getScreenSize();

        if (parentSize.width <= 0 || parentSize.height <= 0) {
            return;
        }
        switch (fitMode) {
            case FIT_WIDTH -> scale = parentSize.getWidth() / spread.getWidth();
            case FIT_HEIGHT -> scale = parentSize.getHeight() / spread.getHeight();
            case FIT_SCREEN -> scale = Math.min(
                    parentSize.getWidth() / spread.getWidth(),
                    parentSize.getHeight() / spread.getHeight()
            );
        }
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        // JViewport moves its view for every kind of pan, including scrollbar actions.
        boolean moved = x != getX() || y != getY();
        if (moved || width != getWidth() || height != getHeight()) {
            zoomAnchor = null;
        }
        super.setBounds(x, y, width, height);
        if (moved && spread != null && isShowing()) {
            refineTimer.restart();
        }
    }

    public void zoomAt(double factor, Point viewportAnchor, JScrollPane scroll) {
        if (spread == null || !Double.isFinite(factor) || factor <= 0) {
            return;
        }
        double nextScale = Math.clamp(scale * factor, 0.05, 20);
        if (nextScale == scale && fitMode == FitMode.ORIGINAL) {
            return;
        }

        JViewport viewport = scroll.getViewport();
        Rectangle before = imageBounds();
        Rectangle view = viewport.getViewRect();
        boolean centered = viewportAnchor == null || !before.intersection(view).contains(
                view.x + viewportAnchor.x, view.y + viewportAnchor.y);
        Point anchor = centered ? viewportCenter(viewport) : viewportAnchor;
        // Preserve subpixel motion only while zooming the same detail.
        Point2D position = anchor.equals(zoomAnchor) ? zoomPosition : view.getLocation();
        double imageX = (position.getX() + anchor.x - before.x) / before.width;
        double imageY = (position.getY() + anchor.y - before.y) / before.height;

        fitMode = FitMode.ORIGINAL;
        scale = nextScale;
        revalidate();
        scroll.doLayout();
        viewport.doLayout();
        sizeToViewport(viewport);

        Rectangle after = imageBounds();
        if (centered) {
            anchor = viewportCenter(viewport);
        }
        double x = after.x + imageX * after.width - anchor.x;
        double y = after.y + imageY * after.height - anchor.y;
        setViewportPosition(viewport, x, y);
        zoomAnchor = new Point(anchor);
        if (isShowing()) {
            refineTimer.restart();
        }
        repaint();
    }

    void setViewportPosition(JViewport viewport, double x, double y) {
        int maxX = Math.max(0, getWidth() - viewport.getWidth());
        int maxY = Math.max(0, getHeight() - viewport.getHeight());
        zoomPosition.setLocation(Math.clamp(x, 0, maxX), Math.clamp(y, 0, maxY));
        viewport.setViewPosition(new Point((int) Math.round(zoomPosition.x), (int) Math.round(zoomPosition.y)));
    }

    public void zoomAtCenter(double factor, JScrollPane scroll) {
        zoomAt(factor, null, scroll);
    }

    private static Point viewportCenter(JViewport viewport) {
        return new Point(viewport.getWidth() / 2, viewport.getHeight() / 2);
    }

    private Rectangle imageBounds() {
        Dimension size = getPreferredSize();
        return new Rectangle((getWidth() - size.width) / 2, (getHeight() - size.height) / 2,
                size.width, size.height);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        // JComponent has no UI delegate to clear an opaque background for us.
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        if (spread == null) {
            return;
        }

        Graphics2D g2d = (Graphics2D) g;
        Rectangle bounds = imageBounds();
        if (spread.getRight() == null) {
            paintPage(g2d, spread.getLeft(), 0, bounds.x, bounds.y, bounds.width, bounds.height);
            return;
        }

        // Round the shared edge only once, including at fractional zoom.
        int leftWidth = (int) Math.round((double) spread.getLeftWidth() * bounds.width / spread.getWidth());
        paintPage(g2d, spread.getLeft(), 0, bounds.x, bounds.y, leftWidth, bounds.height);
        paintPage(g2d, spread.getRight(), spread.getLeftWidth(),
                bounds.x + leftWidth, bounds.y, bounds.width - leftWidth, bounds.height);
    }

    private void paintPage(Graphics2D graphics, BufferedImage image, int pageX, int x, int y, int width, int height) {
        if (width <= 0 || !graphics.hitClip(x, y, width, height)) {
            return;
        }

        AnimationFrame frame = animationAt(pageX);
        // GIF transparency must reveal the background, never the original still.
        if (frame != null) {
            image = frame.getImage();
        }
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, frame != null || refineTimer.isRunning()
                ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(image, x, y, width, height, this);
    }

    private AnimationFrame animationAt(int pageX) {
        for (int i = 0; i < players.size(); i++) {
            if (animations.get(i).getX() == pageX) {
                return players.get(i).currentFrame();
            }
        }
        return null;
    }

    @Override
    public Dimension getPreferredSize() {
        if (spread == null) {
            return new Dimension(0, 0);
        }
        return new Dimension(
                Math.max(1, (int) (spread.getWidth() * scale)),
                Math.max(1, (int) (spread.getHeight() * scale))
        );
    }
}
