import assert from 'node:assert/strict';
import test from 'node:test';
import { hostReadiness, linuxCaptureState } from '../utils/hostReadiness.ts';
import {
  acknowledgeSettings,
  configBoolean,
  linuxVirtualCaptureWarning,
  settingError,
} from '../utils/settings.ts';
import { settingsFields } from '../configs/settingsSchema.ts';
import {
  NETWORK_PORT_MAX,
  NETWORK_PORT_MIN,
  networkPortError,
  networkPortRows,
  parseNetworkPort,
} from '../utils/network.ts';

test('keyboard and mouse input defaults to Auto with explicit backend overrides', async () => {
  const { settingsDefaults } = await import('../configs/settingsSchema.ts');
  const backend = settingsFields.get('keyboard_mouse_backend');
  assert.ok(backend);
  assert.equal(settingsDefaults.keyboard_mouse_backend, 'auto');
  assert.deepEqual(backend.options?.map((option) => option.value), ['auto', 'sendinput', 'vhf']);
  assert.equal(backend.platform, 'windows');
  assert.equal(backend.restartRequired, true);
});

test('capture verification requires observed event-driven KMS, never configuration alone', () => {
  const configured = {
    virtual_display: { ready: true },
    capture_status: { configured_backend: 'kms' },
  };
  assert.equal(linuxCaptureState(configured), 'configured');
  assert.equal(
    linuxCaptureState({
      ...configured,
      capture_status: { ...configured.capture_status, managed_event_driven: true },
    }),
    'configured',
  );
  assert.equal(
    linuxCaptureState({
      ...configured,
      capture_status: { observed_backend: 'kms', managed_event_driven: true },
    }),
    'active',
  );
  assert.equal(linuxCaptureState({}, 'disabled'), 'physical');
  assert.equal(
    linuxCaptureState({ capture_status: { virtual_display_configured: false } }),
    'physical',
  );
  assert.equal(linuxCaptureState({ virtual_display: { ready: false } }), 'unavailable');
  assert.equal(linuxCaptureState({}), 'unknown');
});

test('readiness remains unknown until encoder readiness is known; physical capture does not require virtual outputs', () => {
  assert.equal(hostReadiness(null, false, false), 'unknown');
  assert.equal(hostReadiness({ platform: 'linux' }, false, false), 'unknown');
  const physical = {
    platform: 'linux',
    encoder_status: { state: 'ready' as const },
    virtual_display: { ready: false },
    capture_status: { virtual_display_configured: false },
  };
  assert.equal(hostReadiness(physical, false, false), 'healthy');
  assert.equal(
    hostReadiness(
      { ...physical, capture_status: { virtual_display_configured: true } },
      false,
      false,
    ),
    'warning',
  );
  assert.equal(hostReadiness(physical, true, false), 'streaming');
  assert.equal(hostReadiness(physical, true, true), 'warning');
});

test('acknowledging a save does not swallow edits made after submission', () => {
  const original = { stream_audio: true, mouse: true };
  const submitted = { stream_audio: false };
  const current = { stream_audio: false, mouse: false };
  const baseline = acknowledgeSettings(original, submitted);
  assert.deepEqual(baseline, { stream_audio: false, mouse: true });
  assert.notDeepEqual(baseline, current);
});

test('typed validation catches malformed dimensions, arrays and out-of-range values', () => {
  assert.ok(settingError(settingsFields.get('dd_manual_resolution'), '0x1440'));
  assert.equal(settingError(settingsFields.get('dd_manual_resolution'), '2560x1440'), undefined);
  assert.ok(settingError(settingsFields.get('port'), 999999));
  assert.ok(settingError(settingsFields.get('keybindings'), '{}'));
  assert.equal(settingError(settingsFields.get('keybindings'), '[16, 17]'), undefined);
});

test('network base port bounds protect every derived listener', () => {
  assert.equal(NETWORK_PORT_MIN, 1029);
  assert.equal(NETWORK_PORT_MAX, 65514);
  assert.equal(networkPortError(1028), 'dependent-low');
  assert.equal(networkPortError(1029), undefined);
  assert.deepEqual(
    networkPortRows(1029).map((row) => row.ports),
    ['1024', '1029', '1030', '1050', '1038 - 1040'],
  );
  assert.equal(networkPortError(65514), undefined);
  assert.deepEqual(
    networkPortRows(65514).map((row) => row.ports),
    ['65509', '65514', '65515', '65535', '65523 - 65525'],
  );
  assert.equal(networkPortError(65515), 'dependent-high');
});

test('invalid, empty, decimal and NaN network drafts show no fabricated listeners', () => {
  for (const value of ['', '1029.5', NaN, null, undefined, 'not-a-port']) {
    assert.equal(parseNetworkPort(value), null);
    assert.deepEqual(networkPortRows(value), []);
  }
  assert.equal(
    settingError(settingsFields.get('port'), ''),
    'ui.settings.validation.port_required',
  );
  assert.equal(
    settingError(settingsFields.get('port'), 1029.5),
    'ui.settings.validation.port_integer',
  );
  assert.equal(
    settingError(settingsFields.get('port'), NaN),
    'ui.settings.validation.port_integer',
  );
});

test('API boolean strings keep disabled preferences disabled', () => {
  for (const value of ['false', 'disabled', '0', false])
    assert.equal(configBoolean(value, true), false);
  for (const value of ['true', 'enabled', '1', true]) assert.equal(configBoolean(value), true);
});

test('every runtime override has an editor or belongs to the adapter pair', async () => {
  const { clientOverrideableKeys } = await import('../configs/settingsSchema.ts');
  for (const key of clientOverrideableKeys)
    assert.ok(key === 'adapter_pnp_id' || settingsFields.has(key), key);
});

// Every setting the former settings page could change (193 of them). None may get lost.
const FORMER_SETTINGS = `
  locale sunshine_name min_log_level enable_pairing enable_discovery global_prep_cmd
  global_state_cmd server_cmd notify_pre_releases update_check_interval
  session_token_ttl_seconds remember_me_refresh_token_ttl_seconds system_tray
  session_history_enabled session_history_ttl_days session_history_db_size_limit_mb system_tray
  hide_tray_controls realtime_stats_enabled realtime_stats_poll_interval_ms
  realtime_stats_history_retention_seconds realtime_stats_max_history_points
  realtime_stats_pause_when_hidden realtime_stats_show_active_sessions
  realtime_stats_show_host_stats realtime_stats_show_host_charts
  realtime_stats_show_session_history controller gamepad ds4_back_as_touchpad_click
  proton_dualsense_compatibility dualsense_haptics_gain motion_as_ds4 touchpad_as_ds4
  back_button_timeout guide_button_key guide_button_controller keyboard key_repeat_delay
  key_repeat_frequency always_send_scancodes key_rightalt_to_key_win mouse
  high_resolution_scrolling native_pen_touch enable_input_only_mode forward_rumble keybindings
  ds5_inputtino_randomize_mac audio_sink audio_sink_capture_only virtual_sink
  install_steam_audio_drivers stream_audio keep_sink_default auto_capture_sink adapter_name
  adapter_pnp_id output_name virtual_display_mode virtual_display_layout
  virtual_display_max_clients remote_monitor_mute_audio remote_monitor_disconnect_on_stream_end
  remote_monitor_disconnect_on_client_disconnect remote_monitor_terminate_on_first_request
  remote_monitor_confirm_app_replacement dd_configuration_option dd_resolution_option
  dd_manual_resolution dd_refresh_rate_option dd_manual_refresh_rate dd_hdr_option
  dd_hdr_request_override dd_config_revert_delay dd_remove_virtual_display_after_restore
  dd_config_revert_on_disconnect dd_paused_virtual_display_timeout_secs
  dd_always_restore_from_golden dd_display_helper_engine dd_snapshot_exclude_devices
  end_stream_hotkey end_stream_hotkey_modifiers dd_snapshot_restore_hotkey
  dd_snapshot_restore_hotkey_modifiers dd_use_sunshine_virtual_display_driver vulkan_hdr_layer
  wayland_hdr_compatibility dd_activate_virtual_display dd_virtual_display_scale
  dd_virtual_display_permanent_count dd_mode_remapping dd_wa_dummy_plug_hdr10 rtx_hdr
  rtx_hdr_force_sdr rtx_hdr_peak_brightness rtx_hdr_sdr_brightness rtx_hdr_middle_gray
  rtx_hdr_contrast rtx_hdr_saturation max_bitrate minimum_fps_target fallback_mode
  lossless_scaling_path lossless_scaling_legacy_auto_detect upnp address_family bind_address
  port origin_web_ui_allowed csrf_allowed_origins external_ip lan_encryption_mode
  wan_encryption_mode ping_timeout control_peer_timeout video_max_batch_size_kb
  pyrowave_critical_fec_percentage file_apps credentials_file log_path pkey cert file_state
  vibeshine_file_state playnite_auto_sync playnite_sync_all_installed playnite_recent_games
  playnite_recent_max_age_days playnite_autosync_delete_after_days
  playnite_autosync_require_replacement playnite_autosync_remove_uninstalled app_focus_attempts
  app_focus_timeout_secs app_focus_exit_on_first playnite_fullscreen_entry_enabled
  playnite_sync_categories playnite_sync_plugins playnite_exclude_categories
  playnite_exclude_plugins playnite_exclude_games playnite_install_dir fec_percentage
  limit_framerate qp min_threads hevc_mode av1_mode pyrowave envvar_compatibility_mode
  legacy_ordering ignore_encoder_probe_failure capture encoder frame_limiter_enable
  frame_limiter_provider frame_limiter_fps_limit mangohud_limiter_method
  frame_limiter_auto_virtual_framegen rtss_install_path rtss_frame_limit_type
  frame_limiter_disable_vsync nvenc_preset nvenc_twopass nvenc_spatial_aq nvenc_split_encode
  nvenc_vbv_increase nvenc_realtime_hags nvenc_latency_over_power nvenc_opengl_vulkan_on_dxgi
  nvenc_h264_cavlc nvenc_intra_refresh qsv_preset qsv_coder qsv_slow_hevc amd_usage amd_rc
  amd_qvbr_quality_level amd_enforce_hrd amd_quality amd_preanalysis amd_vbaq amd_coder
  amd_av1_screen_content amd_av1_latency_mode vt_coder vt_software vt_realtime
  vaapi_strict_rc_buffer vk_tune vk_rc_mode sw_preset sw_tune
`;

test('every setting of the former page has a field or a page of its own', async () => {
  const { settingsDestinations } = await import('../configs/settingsSchema.ts');
  const keys = FORMER_SETTINGS.trim().split(/\s+/);
  assert.equal(keys.length, 193);
  for (const key of keys) {
    assert.ok(
      key === 'adapter_pnp_id' ||
        settingsFields.has(key) ||
        settingsDestinations.some((destination) => destination.keys.includes(key)),
      key,
    );
  }
});

test('managed application focus settings are shared across platforms and separate from Playnite', async () => {
  const { settingsCategories, settingsDestinations } = await import('../configs/settingsSchema.ts');
  const focus = settingsCategories.flatMap((category) => category.groups).find((group) => group.id === 'app_focus');
  assert.deepEqual(focus?.fields.map((field) => field.key), [
    'app_focus_attempts', 'app_focus_timeout_secs', 'app_focus_exit_on_first',
  ]);
  for (const field of focus?.fields ?? []) {
    assert.equal(field.platform, undefined);
    assert.ok(!settingsDestinations.some((destination) => destination.keys.includes(field.key)));
  }
});

test('virtual display capacity allows six and stays a bounded global setting', async () => {
  const { settingsDefaults, clientOverrideableKeys } = await import('../configs/settingsSchema.ts');
  const field = settingsFields.get('virtual_display_max_clients');
  assert.equal(settingsDefaults.virtual_display_max_clients, 4);
  assert.equal(field?.min, 1);
  assert.equal(field?.max, 8);
  assert.equal(clientOverrideableKeys.has('virtual_display_max_clients'), false);
  for (const value of [1, 4, 6, 8]) assert.equal(settingError(field, value), undefined);
  for (const value of [0, 9, 5.5, NaN]) assert.ok(settingError(field, value));
});

// The warning also covers virtual screens selected per client or application,
// even when the global display mode is physical.
test('Linux explicit non-KMS capture warns without rejecting the selection', () => {
  for (const capture of ['kwin', 'wlr', 'portal', 'gamescope', 'x11', 'nvfbc']) {
    assert.equal(linuxVirtualCaptureWarning('linux', capture), true);
    assert.equal(settingError(settingsFields.get('capture'), capture), undefined);
  }
  for (const capture of ['', 'kms', undefined]) {
    assert.equal(linuxVirtualCaptureWarning('linux', capture), false);
  }
  assert.equal(linuxVirtualCaptureWarning('windows', 'wgc'), false);
  assert.equal(linuxVirtualCaptureWarning('macos', 'avfoundation'), false);
});

test('client hardware metrics are opt-in and use bounded request sampling', async () => {
  const { settingsDefaults } = await import('../configs/settingsSchema.ts');
  assert.equal(settingsDefaults.hardware_metrics, false);
  assert.equal(settingsDefaults.hardware_metrics_interval, 1000);
  const interval = settingsFields.get('hardware_metrics_interval');
  assert.equal(interval?.min, 500);
  assert.equal(interval?.max, 10000);
  assert.deepEqual(interval?.visibleWhen, { key: 'hardware_metrics', equals: true });
});

test('Guide key binding defaults off, validates integer ranges and is editable per client', async () => {
  const { settingsDefaults, clientOverrideableKeys } = await import('../configs/settingsSchema.ts');
  for (const [key, max] of [['guide_button_key', 255], ['guide_button_controller', 15]] as const) {
    const field = settingsFields.get(key);
    assert.equal(settingsDefaults[key], 0);
    assert.equal(field?.kind, 'number');
    assert.equal(field?.min, 0);
    assert.equal(field?.max, max);
    assert.equal(clientOverrideableKeys.has(key), true);
    for (const value of [0, 1, max]) assert.equal(settingError(field, value), undefined);
    for (const value of [-1, max + 1, 0.5, NaN]) assert.ok(settingError(field, value));
  }
});
