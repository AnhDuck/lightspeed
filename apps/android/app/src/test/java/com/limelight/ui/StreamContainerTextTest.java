package com.limelight.ui;

import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Ways text reaches the PC other than one key at a time: voice typing, emoji, password managers. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33})
public class StreamContainerTextTest {
    private StreamContainer screen;
    private StreamContainer.InputCallbacks pc;

    @Before
    public void setUp() {
        screen = new StreamContainer(ApplicationProvider.getApplicationContext(), null);
        pc = Mockito.mock(StreamContainer.InputCallbacks.class);
        when(pc.handleCommitText(any())).thenReturn(true);
        screen.setInputCallbacks(pc);
    }

    @Test
    public void wordsFromAKeyboardGoToThePcAsText() {
        InputConnection keyboard = screen.onCreateInputConnection(new EditorInfo());
        assertTrue(screen.onCheckIsTextEditor());
        assertTrue(keyboard.commitText("hello", 1));
        verify(pc).handleCommitText("hello");
    }

    @Test
    public void helpersSeeATextBoxAndCanFillIt() {
        AccessibilityNodeInfo seen = AccessibilityNodeInfo.obtain();
        screen.onInitializeAccessibilityNodeInfo(seen);
        assertTrue(seen.isEditable());

        Bundle words = new Bundle();
        words.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "said out loud");
        assertTrue(screen.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_TEXT, words));
        verify(pc).handleCommitText("said out loud");
    }
}
