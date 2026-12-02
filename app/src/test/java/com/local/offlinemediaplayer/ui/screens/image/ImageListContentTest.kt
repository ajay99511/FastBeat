package com.local.offlinemediaplayer.ui.screens.image

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.theme.OfflineMediaPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * I-7.2 — the first tests this screen has ever had.
 *
 * They exist because of the split, not despite it: `ImageListScreen`'s only parameter was a
 * `PlaybackViewModel`, which constructs a `MediaController` and pulls in Hilt and Room, so no
 * assertion could be made about this screen at all. [ImageListContent] takes a list and callbacks.
 *
 * **Why [click] invokes the semantics action rather than `performClick()`.** Every grid cell and
 * every viewer page is a Coil `AsyncImage`, and F-44 measured that under Robolectric an
 * `AsyncImage` leaves the composition in a state where a synthesised touch never reaches the
 * gesture detector — the callback simply never fires. Invoking `OnClick` runs the same lambda the
 * modifier was given, so the wiring is genuinely covered; what is not covered is hit-testing and
 * overlap, which needs a device. This is the same trade-off `MiniPlayerTest` documents.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImageListContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun image(
        id: Long,
        title: String,
    ) = MediaFile(
        id = id,
        uri = Uri.EMPTY,
        title = title,
        duration = 0,
        isVideo = false,
        isImage = true,
    )

    private val threeImages =
        listOf(
            image(1, "beach.jpg"),
            image(2, "mountain.png"),
            image(3, "beach-sunset.jpg"),
        )

    private fun SemanticsNodeInteraction.click() = performSemanticsAction(SemanticsActions.OnClick)

    /**
     * Finds a cell or viewer page by its title.
     *
     * Descriptions carry a position now — "beach.jpg, image 1 of 3" — so an exact match would pin
     * this suite to the wording, which is `imageDescriptionTest`'s job, not this one's.
     */
    private fun node(title: String) = composeRule.onNodeWithContentDescription(title, substring = true)

    private fun setContent(
        images: List<MediaFile> = threeImages,
        isSearchVisible: Boolean = false,
        onRefresh: () -> Unit = {},
        onDeleteImage: (MediaFile) -> Unit = {},
    ) {
        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state = ImageGridState(images = images, isSearchVisible = isSearchVisible),
                    actions = ImageGridActions(refresh = onRefresh, delete = onDeleteImage),
                )
            }
        }
    }

    /**
     * Renders against a list the test can change afterwards.
     *
     * The distinction this exists to draw is the whole of I-7.4: asking to delete and the file
     * actually going away are separate events, separated by a system consent dialog the app does
     * not control. Only a list that changes on the test's command can tell the two apart.
     */
    private fun setMutableContent(
        initial: List<MediaFile> = threeImages,
        onDeleteImage: (MediaFile) -> Unit = {},
    ): (List<MediaFile>) -> Unit {
        var images by mutableStateOf(initial)
        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state = ImageGridState(images = images),
                    actions = ImageGridActions(delete = onDeleteImage),
                )
            }
        }
        return { updated -> composeRule.runOnIdle { images = updated } }
    }

    // ------------------------------------------------------------------ grid

    @Test
    fun everyImageGetsACell() {
        setContent()

        threeImages.forEach { node(it.title).assertIsDisplayed() }
    }

    @Test
    fun anEmptyLibrarySaysSo() {
        setContent(images = emptyList())

        composeRule.onNodeWithText("No images found on device").assertIsDisplayed()
    }

    // ------------------------------------------------------------------ viewer

    @Test
    fun tappingAnImageOpensTheViewer() {
        setContent()

        node("mountain.png").click()

        // The viewer replaces the grid, so the title appears in the top bar as text rather than
        // only as a cell's content description.
        composeRule.onNodeWithText("mountain.png").assertIsDisplayed()
    }

    @Test
    fun theViewerOpensOnTheImageThatWasTapped() {
        setContent()

        node("beach-sunset.jpg").click()

        composeRule.onNodeWithText("beach-sunset.jpg").assertIsDisplayed()
    }

    @Test
    fun backReturnsToTheGrid() {
        setContent()

        node("beach.jpg").click()
        composeRule.onNodeWithContentDescription("Back").click()

        // The viewer's chrome is gone and every cell is back — the viewer shows one image at a
        // time, so all three being present is only true of the grid.
        composeRule.onNodeWithContentDescription("Back").assertIsNotDisplayed()
        threeImages.forEach { node(it.title).assertIsDisplayed() }
    }

    // ------------------------------------------------------------------ deletion wiring

    /**
     * Pins that confirming the dialog reports the image *currently shown*, not the one the viewer
     * was opened on. The two differ as soon as the user swipes, and the list the callback receives
     * is the filtered one.
     */
    @Test
    fun confirmingTheDialogReportsTheImageOnScreen() {
        var deleted: MediaFile? = null
        setContent(onDeleteImage = { deleted = it })

        node("mountain.png").click()
        composeRule.onNodeWithContentDescription("Delete").click()
        composeRule.onNodeWithText(CONFIRM_LABEL).click()

        assertEquals(threeImages[1], deleted)
    }

    /**
     * The version of the above that can actually fail.
     *
     * Opening on an image and deleting it without moving cannot distinguish "the image on screen"
     * from "the image the viewer opened on" — they are the same page. Swiping first is what makes
     * the assertion mean something, and a mutation that deletes `images[initialIndex]` survives the
     * test above and dies here.
     *
     * The pager is driven through its scroll-to-index semantics rather than a swipe gesture,
     * because the pages are `AsyncImage`s and synthesised touches do not reach them under
     * Robolectric (F-44).
     */
    @Test
    fun deletingAfterSwipingReportsTheNewPageNotTheOpeningOne() {
        var deleted: MediaFile? = null
        setContent(onDeleteImage = { deleted = it })

        node("beach.jpg").click()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeRule.onNodeWithContentDescription("Delete").click()
        composeRule.onNodeWithText(CONFIRM_LABEL).click()

        assertEquals(threeImages[2], deleted)
    }

    @Test
    fun dismissingTheDialogDeletesNothing() {
        var deleted: MediaFile? = null
        setContent(onDeleteImage = { deleted = it })

        node("mountain.png").click()
        composeRule.onNodeWithContentDescription("Delete").click()
        composeRule.onNodeWithText("Cancel").click()

        assertEquals(null, deleted)
    }
    // ------------------------------------------------------------------ deletion is list-driven

    /**
     * The regression this task exists for.
     *
     * `createDeleteRequest` only emits an IntentSender; the file survives until the user confirms a
     * system dialog. The viewer used to adjust or close itself the instant the app's own dialog was
     * confirmed, so deleting your only photo dropped you back to the grid before you had agreed to
     * anything — and cancelling left you there having done nothing.
     */
    @Test
    fun confirmingDeletionDoesNotCloseTheViewerBeforeTheFileIsGone() {
        setContent(images = listOf(threeImages[0]))

        node("beach.jpg").click()
        composeRule.onNodeWithContentDescription("Delete").click()
        composeRule.onNodeWithText(CONFIRM_LABEL).click()

        // Still in the viewer: nothing has been removed from the list yet.
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    fun theViewerClosesOnceTheLastImageIsActuallyRemoved() {
        val setImages = setMutableContent(initial = listOf(threeImages[0]))

        node("beach.jpg").click()
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()

        setImages(emptyList())

        composeRule.onNodeWithContentDescription("Back").assertDoesNotExist()
        composeRule.onNodeWithText("No images found on device").assertIsDisplayed()
    }

    /** Removing some other photo must not eject the user from the one they are looking at. */
    @Test
    fun theViewerStaysOpenWhenADifferentImageIsRemoved() {
        val setImages = setMutableContent()

        node("beach.jpg").click()
        setImages(listOf(threeImages[0], threeImages[1]))

        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
        composeRule.onNodeWithText("beach.jpg").assertIsDisplayed()
    }
    // ------------------------------------------------------------------ zoom gates paging

    /**
     * While an image is magnified a horizontal drag must pan it, not move to the next photo, so the
     * pager's own scrolling is switched off. Asserted through the pager's scroll semantics, which
     * `userScrollEnabled = false` removes.
     */
    @Test
    fun pagingIsDisabledWhileTheImageIsZoomed() {
        setContent()

        node("beach.jpg").click()
        composeRule.onNode(hasScrollToIndexAction()).assertExists()

        node("beach.jpg").performTouchInput { doubleClick() }

        composeRule.onNode(hasScrollToIndexAction()).assertDoesNotExist()
    }
    // ------------------------------------------------------------------ accessibility

    /**
     * The grid used to hand TalkBack the bare filename with no sense of place, so a camera roll
     * announced itself as one unlabelled button after another. Position is what makes it navigable
     * without sight.
     */
    @Test
    fun aGridCellIsDescribedWithItsPosition() {
        setContent()

        composeRule
            .onNodeWithContentDescription("mountain.png, image 2 of 3")
            .assertIsDisplayed()
    }

    /**
     * The viewer is a full-screen `Canvas`-like surface driven by `detectTapGestures`, which
     * contributes no semantics whatever. Without an explicit description it is a black rectangle.
     */
    @Test
    fun theViewerPageIsDescribedWithItsPosition() {
        setContent()

        node("beach-sunset.jpg").click()

        composeRule
            .onNodeWithContentDescription("beach-sunset.jpg, image 3 of 3")
            .assertIsDisplayed()
    }

    /** The photo itself must not repeat what its container already says. */
    @Test
    fun theGridDescribesEachPhotoExactlyOnce() {
        setContent()

        node("beach.jpg").assertContentDescriptionEquals("beach.jpg, image 1 of 3")
    }
    // ------------------------------------------------------------------ details and share

    /**
     * The info button existed as a bare `Icon` with no click handler, because the query read three
     * columns and there was nothing to put behind it. This is the other half of that fix.
     */
    @Test
    fun theInfoButtonOpensDetailsForThePhotoOnScreen() {
        val described =
            image(9, "portrait.jpg").copy(width = 4032, height = 3024, size = 2_048, bucketName = "Camera")
        setContent(images = listOf(described))

        node("portrait.jpg").click()
        composeRule.onNodeWithContentDescription("Details").click()

        // Asserted on rows only the sheet can produce: both the title and folder name appear twice,
        // since the viewer's top bar is still behind the sheet showing them.
        //
        // `assertExists` rather than `assertIsDisplayed` because the test window is shorter than a
        // real phone, so rows past the first fall outside its bounds. What is being pinned is that
        // the sheet opened with this photo's details in it, not where they landed on screen.
        composeRule.onNodeWithText("4032 × 3024 (12.2 MP)").assertExists()
        composeRule.onNodeWithText("Folder").assertExists()
    }

    @Test
    fun shareReportsThePhotoOnScreen() {
        var shared: MediaFile? = null
        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state = ImageGridState(images = threeImages),
                    actions = ImageGridActions(share = { shared = it }),
                )
            }
        }

        node("beach-sunset.jpg").click()
        composeRule.onNodeWithContentDescription("Share").click()

        assertEquals(threeImages[2], shared)
    }
    // ------------------------------------------------------------------ selection

    private fun setSelectableContent(
        selection: ImageSelection,
        actions: ImageSelectionActions,
    ) {
        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state = ImageGridState(images = threeImages, selection = selection),
                    actions = ImageGridActions(selection = actions),
                )
            }
        }
    }

    @Test
    fun longPressingAPhotoStartsSelectionOnIt() {
        var started: Long? = null
        setSelectableContent(ImageSelection(), ImageSelectionActions(start = { started = it }))

        node("mountain.png").performSemanticsAction(SemanticsActions.OnLongClick)

        assertEquals(threeImages[1].id, started)
    }

    /**
     * Once selection is active a tap toggles rather than opens. Getting this wrong is the bug where
     * trying to pick a second photo throws the user into the viewer instead.
     */
    @Test
    fun tappingDuringSelectionTogglesInsteadOfOpeningTheViewer() {
        var toggled: Long? = null
        setSelectableContent(
            ImageSelection(isActive = true, selectedIds = setOf(1L)),
            ImageSelectionActions(toggle = { toggled = it }),
        )

        node("beach-sunset.jpg").click()

        assertEquals(threeImages[2].id, toggled)
        composeRule.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    /** The tick is a purely visual signal; without this a screen reader cannot hear what is chosen. */
    @Test
    fun aSelectedPhotoReportsItsStateToAScreenReader() {
        setSelectableContent(ImageSelection(isActive = true, selectedIds = setOf(2L)), ImageSelectionActions())

        node("mountain.png").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
        node("beach.jpg").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Not selected"))
    }

    @Test
    fun theSelectionBarReplacesTheSearchBoxAndCountsWhatIsChosen() {
        setSelectableContent(ImageSelection(isActive = true, selectedIds = setOf(1L, 2L)), ImageSelectionActions())

        composeRule.onNodeWithText("2 selected").assertIsDisplayed()
    }

    /**
     * An empty selection is reachable — long-press then deselect — and deleting nothing is not an
     * action, so the control reports itself as unavailable rather than quietly doing nothing.
     */
    @Test
    fun deleteIsUnavailableWhileNothingIsSelected() {
        setSelectableContent(ImageSelection(isActive = true), ImageSelectionActions())

        composeRule.onNodeWithContentDescription("Delete selected").assertIsNotEnabled()
    }

    @Test
    fun deletingTheSelectionAsksBeforeDoingIt() {
        var deleted = false
        setSelectableContent(
            ImageSelection(isActive = true, selectedIds = setOf(1L, 2L)),
            ImageSelectionActions(deleteSelected = { deleted = true }),
        )

        composeRule.onNodeWithContentDescription("Delete selected").performClick()
        assertEquals(false, deleted)

        composeRule.onNodeWithText(CONFIRM_LABEL).performClick()
        assertEquals(true, deleted)
    }

    @Test
    fun closingTheSelectionBarClearsTheSelection() {
        var cleared = false
        setSelectableContent(
            ImageSelection(isActive = true, selectedIds = setOf(1L)),
            ImageSelectionActions(clear = { cleared = true }),
        )

        composeRule.onNodeWithContentDescription("Cancel selection").performClick()

        assertEquals(true, cleared)
    }

    // ------------------------------------------------------------------ favorites, multi-share, folders

    @Test
    fun viewerFavoriteToggleReportsImageAndReflectsFavoriteState() {
        var favoriteIds by mutableStateOf(emptySet<Long>())
        val toggled = mutableListOf<MediaFile>()

        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state = ImageGridState(images = threeImages, favoriteIds = favoriteIds),
                    actions =
                        ImageGridActions(
                            toggleFavorite = { image ->
                                toggled.add(image)
                                favoriteIds =
                                    if (image.id in favoriteIds) {
                                        favoriteIds - image.id
                                    } else {
                                        favoriteIds + image.id
                                    }
                            },
                        ),
                )
            }
        }

        node("mountain.png").click()
        composeRule.onNodeWithContentDescription("Add to favorites").performClick()

        assertEquals(listOf(threeImages[1]), toggled)
        composeRule.onNodeWithContentDescription("Remove from favorites").assertIsDisplayed()
    }

    @Test
    fun viewerTopBarShowsFolderSubtitleWhenPresent() {
        val withFolder = image(10, "sunset.jpg").copy(bucketName = "Camera")
        setContent(images = listOf(withFolder))

        node("sunset.jpg").click()

        composeRule.onNodeWithText("Camera").assertIsDisplayed()
    }

    @Test
    fun selectionBarFavoritesAndSharesSelectedImages() {
        var favoritedArg: Boolean? = null
        var shared = false

        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state =
                        ImageGridState(
                            images = threeImages,
                            favoriteIds = setOf(1L),
                            selection = ImageSelection(isActive = true, selectedIds = setOf(1L, 2L)),
                        ),
                    actions =
                        ImageGridActions(
                            selection =
                                ImageSelectionActions(
                                    favoriteSelected = { favoritedArg = it },
                                    shareSelected = { shared = true },
                                ),
                        ),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Favorite selected").performClick()
        assertEquals(true, favoritedArg)

        composeRule.onNodeWithContentDescription("Share selected").performClick()
        assertEquals(true, shared)
    }

    @Test
    fun selectionBarUnfavoritesWhenAllSelectedAreAlreadyFavorites() {
        var favoritedArg: Boolean? = null

        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state =
                        ImageGridState(
                            images = threeImages,
                            favoriteIds = setOf(1L, 2L),
                            selection = ImageSelection(isActive = true, selectedIds = setOf(1L, 2L)),
                        ),
                    actions =
                        ImageGridActions(
                            selection = ImageSelectionActions(favoriteSelected = { favoritedArg = it }),
                        ),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Remove selected from favorites").performClick()
        assertEquals(false, favoritedArg)
    }

    @Test
    fun folderViewShowsBreadcrumbAndInvokesBackAndCustomEmptyMessage() {
        var backedOut = false

        composeRule.setContent {
            OfflineMediaPlayerTheme {
                ImageListContent(
                    state =
                        ImageGridState(
                            images = emptyList(),
                            emptyMessage = "No favorite images yet.",
                            folderTitle = "Camera",
                        ),
                    onBack = { backedOut = true },
                )
            }
        }

        composeRule.onNodeWithText("Folders").assertIsDisplayed()
        composeRule.onNodeWithText("Camera").assertIsDisplayed()
        composeRule.onNodeWithText("No favorite images yet.").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(true, backedOut)
    }

    private companion object {
        /**
         * The confirm button's label, which depends on whether photos move to the trash.
         *
         * These tests run at SDK 34, where they do — so the button reads "Move to Trash", not
         * "Delete". Spelled out rather than derived from `deletePrompt`, so that changing the copy
         * breaks a test instead of silently agreeing with itself.
         */
        const val CONFIRM_LABEL = "Move to Trash"
    }
}
