package app.sniff.seeker

import app.sniff.seeker.check.Example
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckPasteTest {
    @Test
    fun `a link and a repeated paste each trigger one look`() {
        val model = CheckViewModel()
        model.onPaste("https://solscan.io/token/${Example.ADDRESS}")
        assertEquals(Example.ADDRESS, model.input)
        assertEquals(1, model.state.value.pasteId)
        model.onPaste(Example.ADDRESS)
        assertEquals(2, model.state.value.pasteId)
    }

    @Test
    fun `typing and invalid text stay quiet but a keyboard paste counts`() {
        val model = CheckViewModel()
        Example.ADDRESS.forEach { model.onInputChange(model.input + it) }
        model.onPaste("no token here")
        model.onInputChange("")
        assertEquals(0, model.state.value.pasteId)
        model.onInputChange(Example.ADDRESS)
        assertEquals(1, model.state.value.pasteId)
        model.onInputChange("2s9ycNwMgVCB4SWtXmTu14w1ospd88MVYZdHLVEHLdVC")
        assertEquals(2, model.state.value.pasteId)
    }
}
