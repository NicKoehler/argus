import unittest

import bridge


def media_draft(state):
    return {
        "name": "DND when media starts",
        "trigger": {"type": "media", "state": state},
        "actions": [{"type": "set_dnd", "mode": "TOTAL"}],
    }


class MediaTriggerTest(unittest.TestCase):
    def test_media_playing_and_stopped_are_valid_and_other_states_are_rejected(self):
        for state in ("PLAYING", "STOPPED"):
            with self.subTest(state=state):
                self.assertTrue(
                    bridge.validate_draft(
                        media_draft(state),
                        {"set_dnd"},
                        set(),
                        set(),
                        {"media"},
                    )
                )
        self.assertFalse(
            bridge.validate_draft(
                media_draft("PAUSED"),
                {"set_dnd"},
                set(),
                set(),
                {"media"},
            )
        )

    def test_media_span_with_restore_is_valid(self):
        draft = media_draft("PLAYING")
        draft["exit"] = {
            "trigger": {"type": "media", "state": "STOPPED"},
            "restore": True,
            "actions": [],
        }
        self.assertTrue(
            bridge.validate_draft(
                draft,
                {"set_dnd"},
                set(),
                set(),
                {"media"},
            )
        )

    def test_media_span_validates_exit_actions(self):
        draft = media_draft("PLAYING")
        draft["exit"] = {
            "trigger": {"type": "media", "state": "STOPPED"},
            "restore": False,
            "actions": [{"type": "set_dnd", "mode": "OFF"}],
        }
        self.assertTrue(
            bridge.validate_draft(
                draft,
                {"set_dnd"},
                set(),
                set(),
                {"media"},
            )
        )

    def test_span_rejects_one_shot_start_and_exit(self):
        one_shot_start = media_draft("PLAYING")
        one_shot_start["trigger"] = {"type": "immediate"}
        one_shot_start["exit"] = {
            "trigger": {"type": "media", "state": "STOPPED"},
            "restore": True,
            "actions": [],
        }
        self.assertFalse(
            bridge.validate_draft(
                one_shot_start,
                {"set_dnd"},
                set(),
                set(),
                {"immediate", "media"},
            )
        )

        one_shot_exit = media_draft("PLAYING")
        one_shot_exit["exit"] = {
            "trigger": {"type": "immediate"},
            "restore": True,
            "actions": [],
        }
        self.assertFalse(
            bridge.validate_draft(
                one_shot_exit,
                {"set_dnd"},
                set(),
                set(),
                {"immediate", "media"},
            )
        )

    def test_media_is_retained_in_manifest_and_documented_in_prompt(self):
        request = {
            "schema_version": bridge.COMPILE_SCHEMA_VERSION,
            "request_id": "req-media-test",
            "message": "Quando parte la musica attiva DND",
            "manifest": {
                "device_model": "Pixel 7 Pro",
                "android_api": 36,
                "shizuku_available": False,
                "granted_permissions": [],
                "available_tools": ["set_dnd"],
                "unavailable_tools": {},
                "whitelisted_contacts": [],
                "state_keys": {},
                "available_triggers": ["time", "media"],
                "state_readers": {
                    "policy_version": bridge.STATE_QUERY_POLICY_VERSION,
                    "families": list(bridge.STATE_QUERY_FAMILIES),
                    "limits": dict(bridge.STATE_READER_LIMITS),
                },
            },
            "state": {"values": {}},
        }
        bridge.validate_manifest(request["manifest"], bridge.COMPILE_SCHEMA_VERSION)
        self.assertEqual(request["manifest"]["available_triggers"], ["time", "media"])
        prompt = bridge.build_prompt(request)
        self.assertIn('- {"type":"media", "state":"PLAYING"|"STOPPED"}', prompt)
        self.assertIn('"exit": {"trigger":Trigger, "restore":boolean, "actions":[Action, ...]}', prompt)


if __name__ == "__main__":
    unittest.main()
