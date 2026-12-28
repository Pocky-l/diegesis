package com.pockyl.diegesis.gametest;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.Diegesis;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Every game test of the library, run headless by {@code gradlew :neoforge:runGameTestServer}: a function in the test function
 * registry and a test instance each, registered only when game tests are on. The tests themselves live in the classes of this
 * package; a new one adds a row here. Structures: {@code empty} (no blocks) and {@code box}, in {@code data/diegesis/structure}.
 */
public final class GameTests {
    /** The ticks a test has unless its row names another. */
    private static final int TIMEOUT = 100;
    private static final Identifier BOX = DiegesisMod.id("box");
    private static final Identifier EMPTY = DiegesisMod.id("empty");
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION,
            Diegesis.MOD_ID);
    private static final List<Test> TESTS = new ArrayList<>();

    private record Test(String name, Consumer<GameTestHelper> function, Identifier structure, int timeout) {
    }

    static {
        // HandTurnTests
        test("hand_is_taken_and_given_back", HandTurnTests::handIsTakenAndGivenBack, EMPTY);
        test("refused_hand_is_left", HandTurnTests::refusedHandIsLeft, EMPTY);
        test("free_hand_is_settled", HandTurnTests::freeHandIsSettled, EMPTY);
        // CameraGameTests
        test("the_parallax_and_the_pitch_keys_parse", CameraGameTests::theParallaxAndThePitchKeysParse, EMPTY);
        test("the_camera_swings_round_its_target", CameraGameTests::theCameraSwingsRoundItsTarget, EMPTY);
        test("a_ghost_stands_as_its_slot_or_as_asked", CameraGameTests::aGhostStandsAsItsSlotOrAsAsked, EMPTY);
        // FinePointerTests
        test("slow_drag_is_even", FinePointerTests::slowDragIsEven, EMPTY);
        test("foreign_cursor_stands", FinePointerTests::foreignCursorStands, EMPTY);
        // FeedbackGameTests
        test("effects_and_particle_styles_parse", FeedbackGameTests::effectsAndParticleStylesParse, EMPTY);
        test("feedback_parses_and_changes_nothing_by_default", FeedbackGameTests::feedbackParsesAndChangesNothingByDefault, EMPTY);
        test("particle_styles_have_a_core", FeedbackGameTests::particleStylesHaveACore, EMPTY);
        test("marks_come_from_the_node_and_its_liquid", FeedbackGameTests::marksComeFromTheNodeAndItsLiquid, EMPTY);

        // ListenerGameTests
        test("listeners_refuse_but_never_allow", ListenerGameTests::listenersRefuseButNeverAllow, BOX);
        test("failing_rule_takes_nothing", ListenerGameTests::failingRuleTakesNothing, BOX);

        // MenuGameTests
        test("menu_clicks_craft_a_pickaxe", MenuGameTests::menuClicksCraftAPickaxe, BOX);
        test("menu_clicks_bulk_craft_and_spread", MenuGameTests::menuClicksBulkCraftAndSpread, BOX);
        test("menu_keys_swap_throw_and_put_away", MenuGameTests::menuKeysSwapThrowAndPutAway, BOX);
        test("the_off_hand_moves_through_vanilla_swaps", MenuGameTests::theOffHandMovesThroughVanillaSwaps, BOX);
        test("furnace_shift_clicks_route_as_vanilla", MenuGameTests::furnaceShiftClicksRouteAsVanilla, BOX);
        test("menu_stations_check_their_binding", MenuGameTests::menuStationsCheckTheirBinding, EMPTY);

        // ModGameTests
        test("mod_loads", ModGameTests::modLoads, EMPTY);
        test("clicks_move_stacks_like_vanilla", ModGameTests::clicksMoveStacksLikeVanilla, EMPTY);
        test("a_right_click_puts_the_hand_away", ModGameTests::aRightClickPutsTheHandAway, EMPTY);
        test("bound_slots_are_a_window_on_their_storage", ModGameTests::boundSlotsAreAWindowOnTheirStorage, EMPTY);
        test("clicks_respect_slot_rules", ModGameTests::clicksRespectSlotRules, EMPTY);
        test("shift_double_click_and_spread", ModGameTests::shiftDoubleClickAndSpread, EMPTY);
        test("outputs_come_from_the_logic", ModGameTests::outputsComeFromTheLogic, EMPTY);
        test("controls_stay_in_range", ModGameTests::controlsStayInRange, EMPTY);
        test("multiblocks_open_at_their_main_block", ModGameTests::multiblocksOpenAtTheirMainBlock, BOX);
        test("pouring_keeps_the_volume", ModGameTests::pouringKeepsTheVolume, EMPTY);
        test("the_server_paces_pouring", ModGameTests::theServerPacesPouring, BOX);
        test("placed_items_stand_where_they_are_put", ModGameTests::placedItemsStandWhereTheyArePut, EMPTY);
        test("a_squeezed_thing_remembers_its_size", ModGameTests::aSqueezedThingRemembersItsSize, EMPTY);
        test("a_thing_on_its_side_keeps_its_whole_turn", ModGameTests::aThingOnItsSideKeepsItsWholeTurn, EMPTY);
        test("strokes_are_for_nodes_without_a_role", ModGameTests::strokesAreForNodesWithoutARole, EMPTY);
        test("state_saves_and_syncs", ModGameTests::stateSavesAndSyncs, EMPTY);
        test("station_data_saves_and_syncs", ModGameTests::stationDataSavesAndSyncs, EMPTY);
        test("state_skips_items_of_removed_mods", ModGameTests::stateSkipsItemsOfRemovedMods, EMPTY);
        test("players_take_the_nearest_free_seat_and_sit", ModGameTests::playersTakeTheNearestFreeSeatAndSit, BOX);
        test("messages_round_trip", ModGameTests::messagesRoundTrip, EMPTY);
        test("scenes_parse_and_report_errors", ModGameTests::scenesParseAndReportErrors, EMPTY);
        test("tipping_keeps_the_liquid", ModGameTests::tippingKeepsTheLiquid, EMPTY);
        test("node_templates_expand", ModGameTests::nodeTemplatesExpand, EMPTY);
        test("session_returns_items_on_close", ModGameTests::sessionReturnsItemsOnClose, BOX);
        test("walking_away_or_logging_out_gives_items_back", ModGameTests::walkingAwayOrLoggingOutGivesItemsBack, BOX);
        test("many_stations_stay_cheap", ModGameTests::manyStationsStayCheap, BOX, 200);
        test("a_mass_is_read_from_the_scene", ModGameTests::aMassIsReadFromTheScene, EMPTY);
        test("a_mass_keeps_its_furrows_as_firmly_as_it_is_made", ModGameTests::aMassKeepsItsFurrowsAsFirmlyAsItIsMade, EMPTY);
        test("opening_asks_claims_not_the_clicks_work", ModGameTests::openingAsksClaimsNotTheClicksWork, BOX);
        test("stations_side_by_side_stay_open_together", ModGameTests::stationsSideBySideStayOpenTogether, BOX);
        test("a_failed_opening_is_a_refusal", ModGameTests::aFailedOpeningIsARefusal, BOX);
        test("an_igniter_lights_the_block_instead_of_opening_it", ModGameTests::anIgniterLightsTheBlockInsteadOfOpeningIt, BOX);

        // PlacingGameTests
        test("physics_rests_where_things_are_put", PlacingGameTests::physicsRestsWhereThingsArePut, EMPTY);
        test("physics_keeps_a_stack_standing", PlacingGameTests::physicsKeepsAStackStanding, EMPTY);
        test("stacking_goes_to_the_top_of_the_pile", PlacingGameTests::stackingGoesToTheTopOfThePile, EMPTY);
        test("a_low_thing_is_all_top_at_any_item_size", PlacingGameTests::aLowThingIsAllTopAtAnyItemSize, EMPTY);
        test("pick_takes_the_exact_hit_first", PlacingGameTests::pickTakesTheExactHitFirst, EMPTY);
        test("a_thin_thing_has_an_edge_to_hit", PlacingGameTests::aThinThingHasAnEdgeToHit, EMPTY);
        test("stacking_follows_the_cursor_on_a_wide_support", PlacingGameTests::stackingFollowsTheCursorOnAWideSupport, EMPTY);
        test("stacking_snaps_to_the_middle", PlacingGameTests::stackingSnapsToTheMiddle, EMPTY);
        test("a_stacked_thing_keeps_its_middle_on_its_support", PlacingGameTests::aStackedThingKeepsItsMiddleOnItsSupport, EMPTY);
        test("the_grip_offset_fades_with_travel", PlacingGameTests::theGripOffsetFadesWithTravel, EMPTY);
        test("a_pile_rides_its_base", PlacingGameTests::aPileRidesItsBase, EMPTY);
        test("a_pile_falls_when_its_base_tips", PlacingGameTests::aPileFallsWhenItsBaseTips, EMPTY);
        test("taking_from_a_pile_lowers_the_rest", PlacingGameTests::takingFromAPileLowersTheRest, EMPTY);
        test("a_dragged_thing_stays_on_its_supports_top", PlacingGameTests::aDraggedThingStaysOnItsSupportsTop, EMPTY);
        test("a_box_half_over_an_open_edge_sits_flat", PlacingGameTests::aBoxHalfOverAnOpenEdgeSitsFlat, EMPTY);
        test("a_box_past_its_middle_falls_off", PlacingGameTests::aBoxPastItsMiddleFallsOff, EMPTY);
        test("a_falling_pile_knocks_and_then_rests_quietly", PlacingGameTests::aFallingPileKnocksAndThenRestsQuietly, EMPTY);
        test("a_lying_flat_thing_does_not_rock", PlacingGameTests::aLyingFlatThingDoesNotRock, EMPTY);
        test("flat_things_stand_flush", PlacingGameTests::flatThingsStandFlush, EMPTY);
        test("flat_things_lie_on_a_lie_surface", PlacingGameTests::flatThingsLieOnALieSurface, EMPTY);
        test("same_things_shift_clicked_onto_a_lie_surface_pile_up", PlacingGameTests::sameThingsShiftClickedOntoALieSurfacePileUp, EMPTY);
        test("a_middle_surface_fills_from_its_middle", PlacingGameTests::aMiddleSurfaceFillsFromItsMiddle, EMPTY);
        test("stacking_shrinks_at_most_a_quarter", PlacingGameTests::stackingShrinksAtMostAQuarter, EMPTY);
        test("a_put_down_sounds_once_as_it_lands", PlacingGameTests::aPutDownSoundsOnceAsItLands, EMPTY);
        test("held_poses_are_sent_in_steps", PlacingGameTests::heldPosesAreSentInSteps, EMPTY);
        test("a_turn_near_square_settles_on_it", PlacingGameTests::aTurnNearSquareSettlesOnIt, EMPTY);
        test("a_near_miss_lands_flush", PlacingGameTests::aNearMissLandsFlush, EMPTY);
        test("a_hand_settles_on_a_square_pose_only_near_it", PlacingGameTests::aHandSettlesOnASquarePoseOnlyNearIt, EMPTY);
        test("what_a_hand_puts_on_its_side_stays_on_its_side", PlacingGameTests::whatAHandPutsOnItsSideStaysOnItsSide, EMPTY);
        test("a_thing_let_go_at_a_lean_rests_against_the_wall", PlacingGameTests::aThingLetGoAtALeanRestsAgainstTheWall, EMPTY);

        // PlacingHeapTests
        test("a_heap_of_flat_things_comes_to_rest", PlacingHeapTests::aHeapOfFlatThingsComesToRest, EMPTY, 600);
        test("a_mixed_heap_comes_to_rest", PlacingHeapTests::aMixedHeapComesToRest, EMPTY, 600);
        test("a_crowded_drawer_comes_to_rest", PlacingHeapTests::aCrowdedDrawerComesToRest, EMPTY, 600);
        test("a_heap_on_an_open_shelf_comes_to_rest", PlacingHeapTests::aHeapOnAnOpenShelfComesToRest, EMPTY, 600);
        test("no_thing_spins_while_a_heap_settles", PlacingHeapTests::noThingSpinsWhileAHeapSettles, EMPTY, 600);
        test("putting_one_more_wakes_only_what_it_touches", PlacingHeapTests::puttingOneMoreWakesOnlyWhatItTouches, EMPTY, 600);
        test("waking_a_heap_ten_times_moves_nothing", PlacingHeapTests::wakingAHeapTenTimesMovesNothing, EMPTY, 600);
        test("a_heavy_block_on_a_flat_thing_stands_still", PlacingHeapTests::aHeavyBlockOnAFlatThingStandsStill, EMPTY, 600);
        test("a_block_woken_again_and_again_never_creeps", PlacingHeapTests::aBlockWokenAgainAndAgainNeverCreeps, EMPTY, 600);
        test("flat_things_across_each_other_lie_still", PlacingHeapTests::flatThingsAcrossEachOtherLieStill, EMPTY, 600);
        test("a_thing_put_inside_another_glides_out", PlacingHeapTests::aThingPutInsideAnotherGlidesOut, EMPTY, 600);
        test("a_standing_flat_thing_under_a_load_rests", PlacingHeapTests::aStandingFlatThingUnderALoadRests, EMPTY, 600);
        test("things_fall_as_gravity_says", PlacingHeapTests::thingsFallAsGravitySays, EMPTY, 600);
        test("a_heap_costs_little", PlacingHeapTests::aHeapCostsLittle, EMPTY, 600);

        // PlacingStressTests
        test("a_full_shelf_left_alone_stays_still", PlacingStressTests::aFullShelfLeftAloneStaysStill, EMPTY, 400);
        test("a_shelf_set_out_before_settles_without_flinging", PlacingStressTests::aShelfSetOutBeforeSettlesWithoutFlinging, EMPTY, 400);
        test("a_fast_drag_never_leaves_things_inside_each_other", PlacingStressTests::aFastDragNeverLeavesThingsInsideEachOther, EMPTY, 400);
        test("a_pile_pushed_into_another_does_not_pass_through_it", PlacingStressTests::aPilePushedIntoAnotherDoesNotPassThroughIt, EMPTY, 400);
        test("a_tower_stays_still_while_something_else_is_dragged", PlacingStressTests::aTowerStaysStillWhileSomethingElseIsDragged, EMPTY, 400);
        test("a_tower_built_by_hand_stands_still", PlacingStressTests::aTowerBuiltByHandStandsStill, EMPTY, 400);
        test("a_stack_squeezed_under_the_shelf_above_stays_still", PlacingStressTests::aStackSqueezedUnderTheShelfAboveStaysStill, EMPTY, 400);
        test("a_rider_carried_into_another_rider_pushes_it", PlacingStressTests::aRiderCarriedIntoAnotherRiderPushesIt, EMPTY, 400);
        test("blocks_let_go_of_mid_swing_stack_and_stand_still", PlacingStressTests::blocksLetGoOfMidSwingStackAndStandStill, EMPTY, 400);
        test("a_block_let_go_of_leaning_under_the_shelf_above_stands_still", PlacingStressTests::aBlockLetGoOfLeaningUnderTheShelfAboveStandsStill, EMPTY, 400);
        test("a_drag_follows_the_cursor_diagonally", PlacingStressTests::aDragFollowsTheCursorDiagonally, EMPTY, 400);
        test("a_flat_thing_let_go_of_at_a_lean_rests_as_it_falls", PlacingStressTests::aFlatThingLetGoOfAtALeanRestsAsItFalls, EMPTY, 400);

        // PlacingSyncTests
        test("what_rests_is_what_the_server_has", PlacingSyncTests::whatRestsIsWhatTheServerHas, EMPTY, 600);
        test("taking_a_thing_leaves_the_others_where_they_rest", PlacingSyncTests::takingAThingLeavesTheOthersWhereTheyRest, EMPTY, 600);
        test("a_server_resend_mid_settle_does_not_pull_things_back", PlacingSyncTests::aServerResendMidSettleDoesNotPullThingsBack, EMPTY, 600);
        test("things_at_rest_never_move_by_themselves", PlacingSyncTests::thingsAtRestNeverMoveByThemselves, EMPTY, 800);

        // HeldGameTests
        test("a_held_station_keeps_its_state_on_the_stack", HeldGameTests::aHeldStationKeepsItsStateOnTheStack, EMPTY);
        test("the_held_stack_cannot_be_taken_while_open", HeldGameTests::theHeldStackCannotBeTakenWhileOpen, EMPTY);
        test("session_items_come_back_from_a_held_station", HeldGameTests::sessionItemsComeBackFromAHeldStation, EMPTY);
        test("a_held_station_ends_when_the_stack_leaves_the_hand", HeldGameTests::aHeldStationEndsWhenTheStackLeavesTheHand, EMPTY);
        test("a_hurt_holder_leaves_only_when_the_station_says_so", HeldGameTests::aHurtHolderLeavesOnlyWhenTheStationSaysSo, EMPTY);
        test("a_held_station_opens_only_as_allowed", HeldGameTests::aHeldStationOpensOnlyAsAllowed, EMPTY);
        test("held_stations_are_built_apart", HeldGameTests::heldStationsAreBuiltApart, EMPTY);
        test("the_held_visual_and_rig_parse", HeldGameTests::theHeldVisualAndRigParse, EMPTY);
        test("a_held_stations_slots_can_be_the_items_own", HeldGameTests::aHeldStationsSlotsCanBeTheItemsOwn, EMPTY);
        test("the_turn_and_the_backdrop_parse", HeldGameTests::theTurnAndTheBackdropParse, EMPTY);
        test("a_scene_on_the_hand_goes_with_its_holder", HeldGameTests::aSceneOnTheHandGoesWithItsHolder, EMPTY);
        test("the_cell_of_a_scene_carried_off_is_free", HeldGameTests::theCellOfASceneCarriedOffIsFree, EMPTY);
        test("a_gesture_opens_what_a_sneaking_use_does", HeldGameTests::aGestureOpensWhatASneakingUseDoes, EMPTY);
        test("the_on_hand_option_parses", HeldGameTests::theOnHandOptionParses, EMPTY);
        test("a_scene_rides_on_the_hand", HeldGameTests::aSceneRidesOnTheHand, EMPTY);
        test("a_page_goes_over_with_the_hand", HeldGameTests::aPageGoesOverWithTheHand, EMPTY);
        test("a_held_station_stays_open_on_the_move", HeldGameTests::aHeldStationStaysOpenOnTheMove, EMPTY);
        test("a_held_station_opens_in_a_vehicle", HeldGameTests::aHeldStationOpensInAVehicle, EMPTY);
        test("a_carried_scene_stays_before_the_eyes", HeldGameTests::aCarriedSceneStaysBeforeTheEyes, EMPTY);

        // BookMathTests
        test("book_turns", BookMathTests::bookTurns, EMPTY);
        test("book_leafing", BookMathTests::bookLeafing, EMPTY);
        test("book_search", BookMathTests::bookSearch, EMPTY);
        test("book_pointed_at", BookMathTests::bookPointedAt, EMPTY);

        // BodyGameTests
        test("the_hand_reaches_by_leaning_then_stretching", BodyGameTests::theHandReachesByLeaningThenStretching, EMPTY);
        test("arm_angles_point_where_asked", BodyGameTests::armAnglesPointWhereAsked, EMPTY);
        test("arms_stay_out_of_the_torso_and_head", BodyGameTests::armsStayOutOfTheTorsoAndHead, EMPTY);
        test("player_options_are_data", BodyGameTests::playerOptionsAreData, EMPTY);
        test("body_messages_round_trip", BodyGameTests::bodyMessagesRoundTrip, EMPTY);
        test("the_server_passes_models_on", BodyGameTests::theServerPassesModelsOn, BOX);
        test("grips_are_data", BodyGameTests::gripsAreData, EMPTY);
        test("a_risen_body_stays_up", BodyGameTests::aRisenBodyStaysUp, EMPTY);
        test("the_arm_keeps_out_of_the_face", BodyGameTests::theArmKeepsOutOfTheFace, EMPTY);
        test("the_model_works_only_where_it_fits", BodyGameTests::theModelWorksOnlyWhereItFits, EMPTY);
        test("the_model_finds_its_way_round", BodyGameTests::theModelFindsItsWayRound, BOX);
        test("a_model_sent_back_goes_back", BodyGameTests::aModelSentBackGoesBack, BOX);
        test("a_model_whose_player_is_gone_goes_back", BodyGameTests::aModelWhosePlayerIsGoneGoesBack, BOX, 200);
        test("the_model_moves_softly", BodyGameTests::theModelMovesSoftly, BOX);
        test("reading_is_data", BodyGameTests::readingIsData, BOX);

        // EntityGameTests
        test("an_entity_station_keeps_its_state_on_the_entity", EntityGameTests::anEntityStationKeepsItsStateOnTheEntity, BOX);
        test("a_mob_stands_still_while_worked_at", EntityGameTests::aMobStandsStillWhileWorkedAt, BOX);
        test("an_entity_station_ends_when_its_entity_goes", EntityGameTests::anEntityStationEndsWhenItsEntityGoes, BOX);
        test("entity_station_conditions_and_keys", EntityGameTests::entityStationConditionsAndKeys, BOX);
        test("entity_stations_building_rules", EntityGameTests::entityStationsBuildingRules, EMPTY);
        test("entity_frame_maths_and_messages", EntityGameTests::entityFrameMathsAndMessages, EMPTY);
        test("the_server_holds_a_mob_for_a_client_only_station", EntityGameTests::theServerHoldsAMobForAClientOnlyStation, BOX);
        test("entity_scene_parts_and_cues", EntityGameTests::entityScenePartsAndCues, EMPTY);

        // BehaviorGameTests
        test("inventory_click_keeps_shift_click_stations", BehaviorGameTests::inventoryClickKeepsShiftClickStations, EMPTY);

        // FingerTouchTests
        test("finger_taps", FingerTouchTests::fingerTaps, EMPTY);
        test("trembling_finger_taps_once", FingerTouchTests::tremblingFingerTapsOnce, EMPTY);
        test("finger_pushed_deep_stays_down", FingerTouchTests::fingerPushedDeepStaysDown, EMPTY);
        test("finger_from_the_side_never_presses", FingerTouchTests::fingerFromTheSideNeverPresses, EMPTY);
        test("finger_drags", FingerTouchTests::fingerDrags, EMPTY);
        test("lost_finger_is_no_tap", FingerTouchTests::lostFingerIsNoTap, EMPTY);
        test("finger_goes_by_the_players_metres", FingerTouchTests::fingerGoesByThePlayersMetres, EMPTY);
        test("touch_screen_nodes_are_checked", FingerTouchTests::touchScreenNodesAreChecked, EMPTY);

        // HandUseTests
        test("uses_still_one_hand", HandUseTests::usesStillOneHand, EMPTY);
        test("hand_use_keeps_its_grip", HandUseTests::handUseKeepsItsGrip, EMPTY);
        test("hand_use_after_stations", HandUseTests::handUseAfterStations, EMPTY);
        test("hand_use_takes_hand_whole", HandUseTests::handUseTakesHandWhole, EMPTY);
        test("hand_use_loses_hand", HandUseTests::handUseLosesHand, EMPTY);

        // WorldHandTests
        test("hand_placed_for_a_frame", WorldHandTests::handPlacedForAFrame, EMPTY);
        test("hand_goes_back_from_its_place", WorldHandTests::handGoesBackFromItsPlace, EMPTY);
        test("hand_placed_by_a_stations_frame", WorldHandTests::handPlacedByAStationsFrame, EMPTY);
        test("hand_use_stills_swing", WorldHandTests::handUseStillsSwing, EMPTY);
        test("hand_button_by_its_part", WorldHandTests::handButtonByItsPart, EMPTY);
        test("display_left_beyond_where_it_was_used", WorldHandTests::displayLeftBeyondWhereItWasUsed, EMPTY);
        test("trigger_down_is_not_the_grip", WorldHandTests::triggerDownIsNotTheGrip, EMPTY);

        // HandSettingTests
        test("stations_open_by_nearness", HandSettingTests::stationsOpenByNearness, EMPTY);
        test("stations_wait_for_a_grip", HandSettingTests::stationsWaitForAGrip, EMPTY);
        test("settings_of_an_older_file", HandSettingTests::settingsOfAnOlderFile, EMPTY);
        test("board_stays_put", HandSettingTests::boardStaysPut, EMPTY);
        // OpenReachTests
        test("stations_open_within_their_reach", OpenReachTests::stationsOpenWithinTheirReach, EMPTY);
        test("blocks_kept_far_away_open_no_station", OpenReachTests::blocksKeptFarAwayOpenNoStation, EMPTY);
    }

    private GameTests() {
    }

    private static void test(String name, Consumer<GameTestHelper> function, Identifier structure) {
        test(name, function, structure, TIMEOUT);
    }

    private static void test(String name, Consumer<GameTestHelper> function, Identifier structure, int timeout) {
        TESTS.add(new Test(name, function, structure, timeout));
    }

    public static void register(IEventBus modBus) {
        if (!GameTestHooks.isGametestEnabled()) {
            return;
        }
        for (Test test : TESTS) {
            FUNCTIONS.register(test.name(), test::function);
        }
        FUNCTIONS.register(modBus);
        modBus.addListener(GameTests::registerTests);
    }

    private static void registerTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(DiegesisMod.id("default"),
                new TestEnvironmentDefinition.AllOf(List.of()));
        for (Test test : TESTS) {
            Identifier id = DiegesisMod.id(test.name());
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(environment, test.structure(), test.timeout(), 0, true,
                    Rotation.NONE, false, 1, 1, false, 0);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
    }
}
