package com.xytronix.forgottentemple.settings;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPage;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.DropdownEntryInfo;
import com.hypixel.hytale.server.core.ui.LocalizableString;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.ForgottenTempleMod;
import com.xytronix.forgottentemple.ForgottenTempleMod.WeatherChoice;
import com.xytronix.forgottentemple.settings.TempleSettings.Section;
import com.xytronix.forgottentemple.settings.TempleSettings.Select;
import com.xytronix.forgottentemple.settings.TempleSettings.Toggle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;

public final class TempleSettingsPage extends InteractiveCustomUIPage<TempleSettingsPage.PageData> {

    static final String PAGE_UI = "Pages/ForgottenTempleSettings.ui";
    static final String TOGGLE_UI = "Pages/ForgottenTempleSettingsToggle.ui";
    static final String SELECT_UI = "Pages/ForgottenTempleSettingsSelect.ui";

    private static final Set<TempleSettingsPage> OPEN = ConcurrentHashMap.newKeySet();
    private static final Map<String, String> ROWS = rowSelectors();

    private final ForgottenTempleMod plugin;
    private Map<String, String> shown = Map.of();
    private long refreshId;

    public TempleSettingsPage(@Nonnull PlayerRef playerRef, @Nonnull ForgottenTempleMod plugin) {
        super(playerRef, CustomPageLifetime.CanDismiss, PageData.CODEC);
        this.plugin = plugin;
    }

    public static void open(
            @Nonnull ForgottenTempleMod plugin,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull Store<EntityStore> store,
            @Nonnull PlayerRef playerRef) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.getPageManager().openCustomPage(ref, store, new TempleSettingsPage(playerRef, plugin));
        }
    }

    public static void refreshAll() {
        for (TempleSettingsPage page : OPEN) {
            page.refresh(false);
        }
    }

    static Map<String, String> rowSelectors() {
        Map<String, String> out = new LinkedHashMap<>();
        Map<Section, Integer> next = new EnumMap<>(Section.class);
        for (Toggle toggle : TempleSettings.TOGGLES) {
            out.put(toggle.id(), rowSelector(toggle.section(), next));
        }
        for (Select select : TempleSettings.SELECTS) {
            out.put(select.id(), rowSelector(select.section(), next));
        }
        return out;
    }

    private static String rowSelector(Section section, Map<Section, Integer> next) {
        int index = next.merge(section, 1, Integer::sum) - 1;
        return container(section) + "[" + index + "]";
    }

    static String container(Section section) {
        return "#" + section.name().charAt(0) + section.name().substring(1).toLowerCase() + "Rows";
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commands,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        commands.append(PAGE_UI);
        for (Toggle toggle : TempleSettings.TOGGLES) {
            String row = ROWS.get(toggle.id());
            commands.append(container(toggle.section()), TOGGLE_UI);
            commands.set(row + " #Label.Text", toggle.label());
            events.addEventBinding(
                    CustomUIEventBindingType.ValueChanged,
                    row + " #CheckBox",
                    new EventData()
                            .append(PageData.KEY_ACTION, PageData.TOGGLE)
                            .append(PageData.KEY_ROW, toggle.id())
                            .append(PageData.KEY_CHECKED, row + " #CheckBox.Value"),
                    false);
        }
        for (Select select : TempleSettings.SELECTS) {
            String row = ROWS.get(select.id());
            commands.append(container(select.section()), SELECT_UI);
            commands.set(row + " #Label.Text", select.label());
            events.addEventBinding(
                    CustomUIEventBindingType.ValueChanged,
                    row + " #Dropdown",
                    new EventData()
                            .append(PageData.KEY_ACTION, PageData.SELECT)
                            .append(PageData.KEY_ROW, select.id())
                            .append(PageData.KEY_CHOICE, row + " #Dropdown.Value"),
                    false);
        }
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#ReloadButton",
                EventData.of(PageData.KEY_ACTION, PageData.RELOAD),
                false);
        WeatherChoice choice = plugin.weatherChoice();
        synchronized (this) {
            Map<String, String> values = values(choice, pendingNotice(choice));
            writeValues(values, Map.of(), commands);
            shown = values;
        }
        OPEN.add(this);
        if (choice != plugin.weatherChoice()) {
            refresh(false);
        } else if (!choice.available()) {
            requestNotice(ref, choice, false);
        }
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull PageData data) {
        String command = commandFor(data, plugin);
        if (command == null) {
            refresh(true);
            return;
        }
        String reported = reportedValue(data, command);
        if (reported != null) {
            synchronized (this) {
                Map<String, String> clientView = new LinkedHashMap<>(shown);
                clientView.put(data.row, reported);
                shown = clientView;
            }
        }
        CommandManager.get().handleCommand(playerRef, command).whenComplete((ignored, failure) -> refresh(false));
    }

    private static String reportedValue(PageData data, String command) {
        return switch (data.action) {
            case PageData.TOGGLE -> Boolean.toString(command.endsWith(" on"));
            case PageData.SELECT -> data.choice;
            default -> null;
        };
    }

    static String commandFor(@Nonnull PageData data, @Nonnull ForgottenTempleMod plugin) {
        if (data.action == null) {
            return null;
        }
        switch (data.action) {
            case PageData.TOGGLE -> {
                Toggle toggle = TempleSettings.toggle(data.row);
                if (toggle == null) {
                    return null;
                }
                boolean value =
                        data.checked != null ? data.checked : !toggle.on().test(plugin);
                return toggle.commandLine(value);
            }
            case PageData.SELECT -> {
                Select select = TempleSettings.select(data.row);
                if (select == null || data.choice == null) {
                    return null;
                }
                for (TempleSettings.Choice choice : select.choices()) {
                    if (choice.argument().equals(data.choice)) {
                        return select.commandLine(choice.argument());
                    }
                }
                return null;
            }
            case PageData.RELOAD -> {
                return TempleSettings.RELOAD_COMMAND;
            }
            default -> {
                return null;
            }
        }
    }

    @Override
    public void onDismiss(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        refreshId++;
        OPEN.remove(this);
    }

    private static String pendingNotice(WeatherChoice choice) {
        return choice.available() ? "" : "Stored weather '" + choice.name() + "' is unavailable.";
    }

    private void refresh(boolean force) {
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            OPEN.remove(this);
            return;
        }
        Store<EntityStore> store = ref.getStore();
        boolean queued = ForgottenTempleMod.submitIfRunning(store.getExternalData().getWorld(), () -> {
            WeatherChoice choice = plugin.weatherChoice();
            update(ref, choice, pendingNotice(choice), force);
            if (!choice.available() && OPEN.contains(this)) {
                requestNotice(ref, choice, false);
            }
        });
        if (!queued) {
            OPEN.remove(this);
        }
    }

    private void requestNotice(Ref<EntityStore> ref, WeatherChoice choice, boolean force) {
        long request = ++refreshId;
        plugin.requestWeatherNotice(choice, ref.getStore().getExternalData().getWorld(), notice -> {
            if (request == refreshId) {
                update(ref, choice, notice, force);
            }
        });
    }

    private void update(Ref<EntityStore> ref, WeatherChoice choice, String notice, boolean force) {
        if (!ref.isValid() || playerRef.getReference() != ref || !OPEN.contains(this)) {
            return;
        }
        Player player = ref.getStore().getComponent(ref, Player.getComponentType());
        if (player == null || player.getPageManager().getCustomPage() != this) {
            OPEN.remove(this);
            return;
        }
        UICommandBuilder commands = new UICommandBuilder();
        synchronized (this) {
            Map<String, String> values = values(choice, notice);
            Map<String, String> previous = force ? Map.of() : shown;
            if (values.equals(previous)) {
                return;
            }
            shown = values;
            writeValues(values, previous, commands);
        }
        player.getPageManager().updateLegacyCustomPage(new CustomPage(
                getClass().getName(), false, false, getLifetime(), commands.getCommands(), UIEventBuilder.EMPTY_EVENT_BINDING_ARRAY));
    }

    private Map<String, String> values(WeatherChoice choice, String notice) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Toggle toggle : TempleSettings.TOGGLES) {
            out.put(toggle.id(), Boolean.toString(toggle.on().test(plugin)));
        }
        for (Select select : TempleSettings.SELECTS) {
            out.put(select.id(), select.id().equals("Weather") ? select.choiceFor(choice.name()) : select.selected(plugin));
        }
        out.put("WeatherNotice", notice);
        return out;
    }

    private static void writeValues(
            Map<String, String> values, Map<String, String> previous, UICommandBuilder commands) {
        String notice = values.get("WeatherNotice");
        if (!notice.equals(previous.get("WeatherNotice"))) {
            commands.set("#WeatherNotice.Text", notice);
            commands.set("#WeatherNotice.Visible", !notice.isEmpty());
        }
        for (Toggle toggle : TempleSettings.TOGGLES) {
            String value = values.get(toggle.id());
            if (!value.equals(previous.get(toggle.id()))) {
                commands.set(ROWS.get(toggle.id()) + " #CheckBox.Value", Boolean.parseBoolean(value));
            }
        }
        for (Select select : TempleSettings.SELECTS) {
            String value = values.get(select.id());
            String before = previous.get(select.id());
            if (value.equals(before)) {
                continue;
            }
            String row = ROWS.get(select.id());
            if (before == null || !select.isChoice(value) || !select.isChoice(before)) {
                List<DropdownEntryInfo> entries = new ArrayList<>();
                for (TempleSettings.Choice choice : select.choices()) {
                    entries.add(new DropdownEntryInfo(LocalizableString.fromString(choice.label()), choice.argument()));
                }
                if (!select.isChoice(value)) {
                    entries.add(new DropdownEntryInfo(LocalizableString.fromString("Custom: " + value), value));
                }
                commands.set(row + " #Dropdown.Entries", entries);
            }
            commands.set(row + " #Dropdown.Value", value);
        }
    }

    public static final class PageData {
        static final String KEY_ACTION = "Action";
        static final String KEY_ROW = "Row";
        static final String KEY_CHECKED = "@Checked";
        static final String KEY_CHOICE = "@Choice";
        static final String TOGGLE = "Toggle";
        static final String SELECT = "Select";
        static final String RELOAD = "Reload";

        public static final BuilderCodec<PageData> CODEC = BuilderCodec.builder(PageData.class, PageData::new)
                .append(new KeyedCodec<>(KEY_ACTION, Codec.STRING), (d, v) -> d.action = v, d -> d.action)
                .add()
                .append(new KeyedCodec<>(KEY_ROW, Codec.STRING), (d, v) -> d.row = v, d -> d.row)
                .add()
                .append(new KeyedCodec<>(KEY_CHECKED, Codec.BOOLEAN), (d, v) -> d.checked = v, d -> d.checked)
                .add()
                .append(new KeyedCodec<>(KEY_CHOICE, Codec.STRING), (d, v) -> d.choice = v, d -> d.choice)
                .add()
                .build();

        String action;
        String row;
        Boolean checked;
        String choice;

        static PageData of(String action, String row, Boolean checked, String choice) {
            PageData data = new PageData();
            data.action = action;
            data.row = row;
            data.checked = checked;
            data.choice = choice;
            return data;
        }
    }
}
