package com.limelight.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.limelight.R;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.nvstream.input.KeyboardPacket;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Everything that floats over the PC's picture. The picture always has the whole screen; the only
 * thing on it is one small pair of buttons that can be dragged to any edge and fades when left alone.
 *
 * The keyboard is one tap away, because typing is what people come for: a password, an answer. It brings
 * a row of keys phones don't have. The other button opens a short panel, with among others a text box for
 * writing a whole paragraph before sending it.
 */
@SuppressLint("ViewConstructor")
public class StreamControls extends FrameLayout {
    /** What the controls need from the stream screen. */
    public interface Stream {
        void toggleKeyboard();
        void hideKeyboard();
        void focusStream();
        void sendKeys(short[] keys);
        void sendKey(short key, boolean down);
        /** @param sent runs on the UI thread, only if the PC got it */
        void sendText(String text, boolean pressEnter, Runnable sent);
        void showMonitor(int position);
        boolean canFollowWindow();
        boolean isShowingWholeScreen();
        void toggleWholeScreen();
        boolean isTrackpad();
        /** Trackpad: fingers move the pointer from wherever they are. Otherwise they touch the picture itself. */
        void setTrackpad(boolean trackpad);
        void rotateScreen();
        /** Frame rate, delay and such, in a corner. */
        void toggleHUD();
        void disconnect();
        /** The bottom of the screen is covered up to this height. */
        void coveredFromBelow(int pixels);
    }

    private static final int GLASS = 0xE61B1E24, GLASS_LIGHT = 0xFF343942, ACCENT = 0xFF5B9DFF;
    private static final float IDLE_ALPHA = 0.45f;
    private static final int IDLE_AFTER_MS = 2500;
    private static final int HANDLE_DP = 44, GAP_DP = 8, KEY_ROW_DP = 44;

    private static final int VK_DELETE = 0x2E;

    private static String draft = ""; // outlives the stream screen, so reconnecting keeps it

    private final Stream stream;
    private final SharedPreferences saved;
    private final float density;

    private final View outside;
    private final LinearLayout handle;
    private final ImageView keyboardButton;
    private final ScrollView panel;
    private final LinearLayout panelRows;
    private boolean onMorePage;
    private final HorizontalScrollView keyRow;
    private final LinearLayout composer;
    private final EditText text;
    private final TextView enterChip;

    private final List<TextView> modifierKeys = new ArrayList<>();
    private byte heldModifiers;

    private List<String> monitors = Collections.emptyList();
    private int showingMonitor = -1;

    private Insets edges = Insets.NONE;
    private int keyboardHeight;

    public StreamControls(Context context, Stream stream) {
        super(context);
        this.stream = stream;
        this.saved = context.getSharedPreferences("stream_controls", Context.MODE_PRIVATE);
        this.density = getResources().getDisplayMetrics().density;

        outside = new View(context);
        outside.setOnClickListener(v -> closePanel());
        addView(outside, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        panelRows = new LinearLayout(context);
        panelRows.setOrientation(LinearLayout.VERTICAL);
        panelRows.setPadding(0, dp(6), 0, dp(6));
        panel = new ScrollView(context);
        panel.setBackground(glass(20, GLASS));
        panel.setClipToOutline(true);
        panel.setVerticalScrollBarEnabled(false);
        panel.addView(panelRows);
        addView(panel, new LayoutParams(dp(216), LayoutParams.WRAP_CONTENT));

        keyRow = new HorizontalScrollView(context);
        keyRow.setHorizontalScrollBarEnabled(false);
        keyRow.addView(buildKeys());
        addView(keyRow, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(KEY_ROW_DP), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        text = new EditText(context);
        enterChip = new TextView(context);
        composer = buildComposer();
        addView(composer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        handle = new LinearLayout(context);
        handle.setOrientation(LinearLayout.VERTICAL);
        handle.setBackground(glass(HANDLE_DP / 2f, GLASS));
        keyboardButton = addHandleButton(R.drawable.ic_ls_keyboard, R.string.controls_keyboard, this::toggleKeyboard);
        addHandleButton(R.drawable.ic_ls_handle, R.string.controls_open, this::togglePanel);
        addView(handle, new LayoutParams(dp(HANDLE_DP), dp(2 * HANDLE_DP)));

        for (View v : new View[]{outside, panel, keyRow, composer}) {
            v.setVisibility(GONE);
        }
        ViewCompat.setOnApplyWindowInsetsListener(this, (v, insets) -> {
            edges = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            keyboardMoved(insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            return insets;
        });
        fadeWhenIdle();
    }

    // ---- What the stream screen tells the controls

    public void setMonitors(List<String> names, int showing) {
        monitors = names;
        showingMonitor = showing;
        if (panel.getVisibility() == VISIBLE && !onMorePage) {
            fillPanel();
        }
    }

    /** Modifier keys tapped on the key row and still held for the next key. */
    public byte getHeldModifiers() {
        return heldModifiers;
    }

    /** A key was typed, so Ctrl and friends have done their job. */
    public void keyTyped() {
        releaseModifiers();
    }

    /** Back closes whatever is open, and otherwise opens the panel. */
    public void onBack() {
        if (composer.getVisibility() == VISIBLE) {
            closeComposer();
        } else {
            togglePanel();
        }
    }

    // ---- The buttons

    private ImageView addHandleButton(int icon, int name, Runnable action) {
        ImageView button = new ImageView(getContext());
        button.setImageResource(icon);
        button.setPadding(dp(11), dp(11), dp(11), dp(11));
        button.setContentDescription(getContext().getString(name));
        button.setOnTouchListener(new DragOrTap());
        button.setOnClickListener(v -> action.run());
        handle.addView(button, new LinearLayout.LayoutParams(dp(HANDLE_DP), dp(HANDLE_DP)));
        return button;
    }

    private void toggleKeyboard() {
        closePanel();
        if (keyboardHeight > 0) {
            stream.hideKeyboard();
        } else {
            stream.toggleKeyboard();
        }
    }

    /** Dragging either button moves the pair. */
    private class DragOrTap implements OnTouchListener {
        private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private float grabX, grabY, startX, startY;
        private boolean dragging;

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    wake();
                    startX = event.getRawX();
                    startY = event.getRawY();
                    grabX = handle.getX() - startX;
                    grabY = handle.getY() - startY;
                    dragging = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging && Math.hypot(event.getRawX() - startX, event.getRawY() - startY) > slop) {
                        dragging = true;
                        closePanel();
                    }
                    if (dragging) {
                        handle.setX(event.getRawX() + grabX);
                        handle.setY(event.getRawY() + grabY);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        saved.edit()
                                .putBoolean("left", handle.getX() + handle.getWidth() / 2f < getWidth() / 2f)
                                .putFloat("height", handle.getY() / Math.max(1, getHeight() - handle.getHeight()))
                                .apply();
                        placeHandle(true);
                    } else {
                        v.performClick();
                    }
                    fadeWhenIdle();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    placeHandle(true);
                    fadeWhenIdle();
                    return true;
                default:
                    return false;
            }
        }
    }

    private boolean onLeft() {
        // The right edge is where other apps keep their floating buttons, such as voice typing
        return saved.getBoolean("left", true);
    }

    private int freeHeight() {
        return getHeight() - covered();
    }

    private void placeHandle(boolean slide) {
        int width = dp(HANDLE_DP), height = dp(2 * HANDLE_DP), margin = dp(4);
        float x = onLeft() ? edges.left + margin : getWidth() - edges.right - width - margin;
        float y = saved.getFloat("height", 0.66f) * (getHeight() - height);
        y = Math.max(edges.top + margin, Math.min(y, freeHeight() - height - margin));
        if (slide) {
            handle.animate().x(x).y(y).setDuration(160).start();
        } else {
            handle.setX(x);
            handle.setY(y);
        }
    }

    private final Runnable fade = () -> getHandle().animate().alpha(IDLE_ALPHA).setDuration(400).start();

    private View getHandle() {
        return handle;
    }

    private void wake() {
        removeCallbacks(fade);
        handle.animate().cancel();
        handle.setAlpha(1f);
    }

    private void fadeWhenIdle() {
        removeCallbacks(fade);
        if (panel.getVisibility() != VISIBLE) {
            postDelayed(fade, IDLE_AFTER_MS);
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed) {
            closePanel();
            placeHandle(false);
            sizeComposer();
        }
    }

    // ---- The panel

    private void togglePanel() {
        if (panel.getVisibility() == VISIBLE) {
            closePanel();
            return;
        }
        onMorePage = false;
        fillPanel();
        openPanel();
    }

    private void openPanel() {
        wake();
        outside.setVisibility(VISIBLE);
        panel.setVisibility(VISIBLE);
        panel.setAlpha(0);
        panel.measure(MeasureSpec.makeMeasureSpec(dp(216), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0, freeHeight() - dp(2 * GAP_DP)), MeasureSpec.AT_MOST));
        ViewGroup.LayoutParams size = panel.getLayoutParams();
        size.height = panel.getMeasuredHeight();
        panel.setLayoutParams(size);
        float room = dp(HANDLE_DP) + dp(4) + dp(GAP_DP);
        panel.setX(onLeft() ? edges.left + room : getWidth() - edges.right - room - dp(216));
        float middle = handle.getY() + handle.getHeight() / 2f - size.height / 2f;
        panel.setY(Math.max(dp(GAP_DP), Math.min(middle, freeHeight() - size.height - dp(GAP_DP))));
        panel.animate().alpha(1).setDuration(90).start();
    }

    private void closePanel() {
        outside.setVisibility(GONE);
        panel.setVisibility(GONE);
        fadeWhenIdle();
    }

    private void fillPanel() {
        panelRows.removeAllViews();
        addRow(R.drawable.ic_ls_text, getContext().getString(R.string.controls_write), false, this::openComposer);
        if (stream.canFollowWindow()) {
            addRow(R.drawable.ic_ls_fit, getContext().getString(stream.isShowingWholeScreen() ? R.string.controls_fill : R.string.controls_whole),
                    false, stream::toggleWholeScreen);
        }
        if (monitors.size() > 1) {
            addLine();
            for (int i = 0; i < monitors.size(); i++) {
                int position = i;
                addRow(R.drawable.ic_ls_monitor, monitors.get(i), i == showingMonitor, () -> stream.showMonitor(position));
            }
            addLine();
        }
        addRow(R.drawable.ic_ls_more, getContext().getString(R.string.controls_more), false, this::showMore);
        addRow(R.drawable.ic_ls_disconnect, getContext().getString(R.string.controls_disconnect), false, stream::disconnect);
    }

    /** What is useful now and then, kept off the first page. */
    private void showMore() {
        onMorePage = true;
        panelRows.removeAllViews();
        addShortcut(R.string.controls_switch_window, KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_TAB);
        addShortcut(R.string.controls_show_desktop, KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D);
        addShortcut(R.string.controls_close_window, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_F4);
        addShortcut(R.string.controls_task_manager, KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_ESCAPE);
        addLine();
        boolean trackpad = stream.isTrackpad();
        addRow(0, getContext().getString(R.string.controls_touch), !trackpad, () -> stream.setTrackpad(false));
        addRow(0, getContext().getString(R.string.controls_trackpad), trackpad, () -> stream.setTrackpad(true));
        addLine();
        addRow(0, getContext().getString(R.string.controls_rotate), false, stream::rotateScreen);
        addRow(0, getContext().getString(R.string.controls_stats), false, stream::toggleHUD);
        openPanel();
    }

    private void addShortcut(int label, int... keys) {
        short[] codes = new short[keys.length];
        for (int i = 0; i < keys.length; i++) {
            codes[i] = (short) keys[i];
        }
        addRow(0, getContext().getString(label), false, () -> stream.sendKeys(codes));
    }

    /** @param icon 0 for none */
    private void addRow(int icon, String label, boolean selected, Runnable action) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(16), 0);
        row.setBackground(pressable());
        row.setSelected(selected);

        TextView name = label(label, 15);
        name.setSingleLine();
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameSize = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        if (selected) {
            name.setTextColor(ACCENT);
        }
        if (icon != 0) {
            ImageView image = new ImageView(getContext());
            image.setImageResource(icon);
            if (selected) {
                image.setColorFilter(ACCENT);
            }
            row.addView(image, new LinearLayout.LayoutParams(dp(22), dp(22)));
            nameSize.setMarginStart(dp(14));
        }
        row.addView(name, nameSize);
        row.setContentDescription(label);
        row.setOnClickListener(v -> {
            closePanel();
            action.run();
        });
        panelRows.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(46)));
    }

    private void addLine() {
        View line = new View(getContext());
        line.setBackgroundColor(0x26FFFFFF);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        size.setMargins(dp(16), dp(4), dp(16), dp(4));
        panelRows.addView(line, size);
    }

    // ---- Keys a phone keyboard doesn't have

    private View buildKeys() {
        LinearLayout row = new LinearLayout(getContext());
        row.setPadding(dp(6), 0, dp(6), 0);
        addKey(row, "Esc", KeyboardTranslator.VK_ESCAPE);
        addKey(row, "Tab", KeyboardTranslator.VK_TAB);
        addModifier(row, "Ctrl", KeyboardTranslator.VK_LCONTROL, KeyboardPacket.MODIFIER_CTRL);
        addModifier(row, "Alt", KeyboardTranslator.VK_LMENU, KeyboardPacket.MODIFIER_ALT);
        addModifier(row, "Shift", KeyboardTranslator.VK_LSHIFT, KeyboardPacket.MODIFIER_SHIFT);
        addModifier(row, "Win", KeyboardTranslator.VK_LWIN, KeyboardPacket.MODIFIER_META);
        addKey(row, "←", KeyboardTranslator.VK_LEFT);
        addKey(row, "↑", KeyboardTranslator.VK_UP);
        addKey(row, "↓", KeyboardTranslator.VK_DOWN);
        addKey(row, "→", KeyboardTranslator.VK_RIGHT);
        addKey(row, "Del", VK_DELETE);
        addKey(row, "Home", KeyboardTranslator.VK_HOME);
        addKey(row, "End", KeyboardTranslator.VK_END);
        addKey(row, "PgUp", KeyboardTranslator.VK_PAGE_UP);
        addKey(row, "PgDn", KeyboardTranslator.VK_PAGE_DOWN);
        for (int i = 1; i <= 12; i++) {
            addKey(row, "F" + i, KeyboardTranslator.VK_F1 + i - 1);
        }
        return row;
    }

    private TextView addKeyView(LinearLayout row, String name) {
        TextView key = label(name, 14);
        key.setGravity(Gravity.CENTER);
        key.setMinWidth(dp(42));
        key.setPadding(dp(10), 0, dp(10), 0);
        key.setBackground(glass(10, GLASS));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(36));
        size.setMargins(dp(3), dp(4), dp(3), dp(4));
        row.addView(key, size);
        return key;
    }

    private void addKey(LinearLayout row, String name, int key) {
        addKeyView(row, name).setOnClickListener(v -> {
            stream.sendKeys(new short[]{(short) key});
            // After the key itself is up again
            postDelayed(this::releaseModifiers, 60);
        });
    }

    private void addModifier(LinearLayout row, String name, int key, byte flag) {
        TextView view = addKeyView(row, name);
        view.setTag(new int[]{key, flag});
        view.setOnClickListener(v -> setModifier(view, (heldModifiers & flag) == 0));
        modifierKeys.add(view);
    }

    private void setModifier(TextView view, boolean held) {
        int[] key = (int[]) view.getTag();
        if (held == ((heldModifiers & key[1]) != 0)) {
            return;
        }
        heldModifiers = (byte) (held ? heldModifiers | key[1] : heldModifiers & ~key[1]);
        stream.sendKey((short) key[0], held);
        view.setBackground(glass(10, held ? ACCENT : GLASS));
    }

    private void releaseModifiers() {
        for (TextView view : modifierKeys) {
            setModifier(view, false);
        }
    }

    // ---- The text box

    private LinearLayout buildComposer() {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glass(20, 0xF21B1E24));
        card.setPadding(dp(16), dp(10), dp(8), dp(8));
        card.setClickable(true); // so taps on its edges don't reach the PC

        text.setHint(R.string.controls_write_hint);
        text.setHintTextColor(0x99FFFFFF);
        text.setTextColor(Color.WHITE);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        text.setBackground(null);
        text.setPadding(0, dp(4), dp(8), dp(4));
        text.setGravity(Gravity.TOP | Gravity.START);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        text.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        text.setMinLines(2);
        text.setMaxLines(6);
        card.addView(text, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = new LinearLayout(getContext());
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        TextView close = label(getContext().getString(R.string.controls_close), 14);
        close.setPadding(0, dp(10), dp(16), dp(10));
        close.setOnClickListener(v -> closeComposer());
        buttons.addView(close);
        buttons.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));

        enterChip.setText(R.string.controls_press_enter);
        enterChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        enterChip.setPadding(dp(14), dp(9), dp(14), dp(9));
        enterChip.setOnClickListener(v -> {
            saved.edit().putBoolean("press_enter", !pressEnter()).apply();
            drawEnterChip();
        });
        drawEnterChip();
        buttons.addView(enterChip);

        ImageView send = new ImageView(getContext());
        send.setImageResource(R.drawable.ic_ls_send);
        send.setPadding(dp(12), dp(12), dp(10), dp(12));
        send.setBackground(glass(24, ACCENT));
        send.setContentDescription(getContext().getString(R.string.controls_send));
        send.setOnClickListener(v -> {
            String typed = text.getText().toString();
            if (!typed.isEmpty()) {
                stream.sendText(typed, pressEnter(), () -> {
                    // Leave anything added while it was being sent
                    if (text.getText().toString().equals(typed)) {
                        text.setText("");
                    }
                });
            }
        });
        LinearLayout.LayoutParams sendSize = new LinearLayout.LayoutParams(dp(48), dp(48));
        sendSize.setMarginStart(dp(10));
        buttons.addView(send, sendSize);
        card.addView(buttons, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return card;
    }

    private boolean pressEnter() {
        return saved.getBoolean("press_enter", false);
    }

    private void drawEnterChip() {
        enterChip.setBackground(glass(18, pressEnter() ? ACCENT : GLASS_LIGHT));
        enterChip.setTextColor(Color.WHITE);
        enterChip.setSelected(pressEnter());
    }

    private void sizeComposer() {
        LayoutParams size = (LayoutParams) composer.getLayoutParams();
        // Edge to edge even on a tablet: Close sits by the left thumb and Send by the right
        size.width = getWidth() - dp(2 * GAP_DP) - edges.left - edges.right;
        composer.post(composer::requestLayout);
    }

    private void openComposer() {
        text.setText(draft);
        text.setSelection(draft.length());
        composer.setVisibility(VISIBLE);
        arrangeBottom();
        text.requestFocus();
        ViewCompat.getWindowInsetsController(text).show(WindowInsetsCompat.Type.ime());
    }

    private void closeComposer() {
        draft = text.getText().toString();
        composer.setVisibility(GONE);
        stream.hideKeyboard();
        stream.focusStream();
        arrangeBottom();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (composer.getVisibility() == VISIBLE) {
            draft = text.getText().toString();
        }
        super.onDetachedFromWindow();
    }

    // ---- Making room for the keyboard

    private void keyboardMoved(int height) {
        boolean wasUp = keyboardHeight > 0, isUp = height > 0;
        keyboardHeight = height;
        keyboardButton.setColorFilter(isUp ? ACCENT : Color.WHITE);
        if (wasUp && !isUp) {
            releaseModifiers();
            if (composer.getVisibility() == VISIBLE) {
                closeComposer();
            }
        }
        arrangeBottom();
    }

    private void arrangeBottom() {
        boolean writing = composer.getVisibility() == VISIBLE;
        keyRow.setVisibility(keyboardHeight > 0 && !writing ? VISIBLE : GONE);
        ((LayoutParams) keyRow.getLayoutParams()).bottomMargin = keyboardHeight;
        ((LayoutParams) composer.getLayoutParams()).bottomMargin = keyboardHeight + dp(GAP_DP);
        post(() -> {
            requestLayout();
            post(() -> {
                stream.coveredFromBelow(covered());
                placeHandle(true);
            });
        });
    }

    private int covered() {
        if (composer.getVisibility() == VISIBLE) {
            return keyboardHeight + composer.getHeight() + dp(GAP_DP);
        }
        return keyboardHeight + (keyRow.getVisibility() == VISIBLE ? dp(KEY_ROW_DP) : 0);
    }

    // ---- Looks

    private int dp(float value) {
        return Math.round(value * density);
    }

    private TextView label(String name, int sp) {
        TextView view = new TextView(getContext());
        view.setText(name);
        view.setTextColor(Color.WHITE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return view;
    }

    private GradientDrawable glass(float radiusDp, int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radiusDp * density);
        if (color != ACCENT) {
            shape.setStroke(Math.max(1, dp(0.75f)), 0x33FFFFFF);
        }
        return shape;
    }

    private android.graphics.drawable.Drawable pressable() {
        TypedValue value = new TypedValue();
        getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return androidx.core.content.ContextCompat.getDrawable(getContext(), value.resourceId);
    }
}
