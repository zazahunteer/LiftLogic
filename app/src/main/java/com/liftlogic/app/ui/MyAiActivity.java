package com.liftlogic.app.ui;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.TextView;

import com.google.android.material.textfield.TextInputLayout;
import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.AiError;
import com.liftlogic.app.data.ai.AiProvider;
import com.liftlogic.app.data.ai.AiProviderType;
import com.liftlogic.app.data.ai.AiSession;
import com.liftlogic.app.data.ai.AiState;
import com.liftlogic.app.data.ai.CoachRouter;
import com.liftlogic.app.data.ai.EndpointPolicy;
import com.liftlogic.app.data.ai.ModelPricing;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * My AI (Profile → AI coach → My AI, and the "My AI" button in the chat).
 *
 * The user picks who answers in the coach: LiftLogic's free built-in AI, or
 * their own provider with their own API key (or OpenRouter's official
 * sign-in). Saving a key never shows "Connected": only a real test request
 * that passes does. The screen also holds the fallback switch (with the
 * consent text), the spending limits and the real usage of this month.
 */
public class MyAiActivity extends BaseActivity {
    private static final String STATE_VERIFIER = "openrouter_verifier";

    private AiSession session;
    private AiState state;
    private AiProvider.Call testCall;
    private final OpenRouterSignIn openRouter = new OpenRouterSignIn(this,
            key -> storeKey(AiProviderType.OPENROUTER, key));
    private MyAiBudgetPanel budget;

    private ViewGroup modeRows;
    private TextView builtinUsage;
    private View ownSection;
    private ViewGroup providerRows;
    private TextView accessText;
    private TextView keyStatus;
    private TextInputLayout keyLayout;
    private EditText keyInput;
    private Button deleteKey;
    private Button openRouterSignIn;
    private TextInputLayout endpointLayout;
    private EditText endpointInput;
    private Button saveEndpoint;
    private ViewGroup modelRows;
    private TextView statusText;
    private TextView statusDetail;
    private Button testButton;
    private CompoundButton fallbackSwitch;
    private ViewGroup budgetRows;
    private TextView usageText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireData()) {
            return;
        }
        session = AiSession.get(this);
        if (session == null) {
            finish();
            return;
        }
        state = session.state();
        budget = new MyAiBudgetPanel(this, session, this::render);
        if (savedInstanceState != null && savedInstanceState.getString(STATE_VERIFIER) != null) {
            openRouter.restore(savedInstanceState.getString(STATE_VERIFIER));
        }
        setContentView(R.layout.activity_my_ai);
        setUpToolbar(R.string.coach_settings, true);
        SystemBars.padBottom(findViewById(R.id.scroll));

        modeRows = findViewById(R.id.modeRows);
        builtinUsage = findViewById(R.id.builtinUsage);
        ownSection = findViewById(R.id.ownSection);
        providerRows = findViewById(R.id.providerRows);
        accessText = findViewById(R.id.accessText);
        keyStatus = findViewById(R.id.keyStatus);
        keyLayout = FieldErrors.clearing(findViewById(R.id.keyLayout));
        keyInput = findViewById(R.id.keyInput);
        deleteKey = findViewById(R.id.deleteKey);
        openRouterSignIn = findViewById(R.id.openRouterSignIn);
        endpointLayout = FieldErrors.clearing(findViewById(R.id.endpointLayout));
        endpointInput = findViewById(R.id.endpointInput);
        saveEndpoint = findViewById(R.id.saveEndpoint);
        modelRows = findViewById(R.id.modelRows);
        statusText = findViewById(R.id.statusText);
        statusDetail = findViewById(R.id.statusDetail);
        testButton = findViewById(R.id.testButton);
        fallbackSwitch = findViewById(R.id.fallbackSwitch);
        budgetRows = findViewById(R.id.budgetRows);
        usageText = findViewById(R.id.usageText);

        findViewById(R.id.saveKey).setOnClickListener(button -> saveKey());
        deleteKey.setOnClickListener(button -> confirmDeleteKey());
        openRouterSignIn.setOnClickListener(button -> openRouter.start());
        saveEndpoint.setOnClickListener(button -> saveEndpoint());
        testButton.setOnClickListener(button -> confirmTest());
        findViewById(R.id.useBuiltIn).setOnClickListener(button -> setMode(AiState.Mode.BUILT_IN));
        endpointInput.setText(state.baseUrl);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_VERIFIER, openRouter.verifier());
    }

    @Override
    protected void onDestroy() {
        if (testCall != null) {
            testCall.cancel();
        }
        super.onDestroy();
    }

    private void render() {
        state.rollOver(System.currentTimeMillis(), ZoneId.systemDefault());
        boolean own = state.mode == AiState.Mode.OWN;
        AiProviderType provider = state.provider;
        boolean hasKey = provider != null && session.credentials().has(provider);

        modeRows.removeAllViews();
        MyAiTexts.addRow(modeRows, getString(R.string.my_ai_builtin_title),
                getString(R.string.my_ai_builtin_text, AiState.BUILT_IN_DAILY_LIMIT),
                own ? "" : getString(R.string.selected), row -> setMode(AiState.Mode.BUILT_IN));
        MyAiTexts.addRow(modeRows, getString(R.string.my_ai_own_title), getString(R.string.my_ai_own_text),
                own ? getString(R.string.selected) : "", row -> setMode(AiState.Mode.OWN));
        MyAiTexts.hideLastDivider(modeRows);
        builtinUsage.setText(getString(R.string.ai_builtin_usage, state.builtInCount, AiState.BUILT_IN_DAILY_LIMIT));

        ownSection.setVisibility(own ? View.VISIBLE : View.GONE);
        if (!own) {
            return;
        }

        providerRows.removeAllViews();
        MyAiTexts.addRow(providerRows, provider == null ? getString(R.string.ai_provider_choose) : provider.label, "",
                getString(R.string.change), row -> chooseProvider());
        MyAiTexts.hideLastDivider(providerRows);
        accessText.setText(provider == null ? "" : getString(MyAiTexts.access(provider)));
        accessText.setVisibility(provider == null ? View.GONE : View.VISIBLE);

        String hint = hasKey ? session.credentials().hint(provider) : null;
        keyStatus.setText(provider == null ? "" : hasKey ? getString(R.string.ai_key_saved, hint == null ? "…" : hint)
                : getString(R.string.ai_key_none));
        keyStatus.setVisibility(provider == null ? View.GONE : View.VISIBLE);
        deleteKey.setVisibility(hasKey ? View.VISIBLE : View.GONE);
        openRouterSignIn.setVisibility(provider == AiProviderType.OPENROUTER ? View.VISIBLE : View.GONE);
        boolean custom = provider == AiProviderType.CUSTOM;
        endpointLayout.setVisibility(custom ? View.VISIBLE : View.GONE);
        saveEndpoint.setVisibility(custom ? View.VISIBLE : View.GONE);

        renderModel(provider);
        renderStatus();
        fallbackSwitch.setOnCheckedChangeListener(null);
        fallbackSwitch.setChecked(state.fallbackEnabled);
        fallbackSwitch.setOnCheckedChangeListener((button, checked) -> setFallback(checked));
        budget.render(budgetRows, usageText);
    }

    private void renderModel(AiProviderType provider) {
        modelRows.removeAllViews();
        ModelPricing.Price known = ModelPricing.knownPrice(provider, state.model);
        String priceLine = known == null ? getString(R.string.ai_price_unknown)
                : getString(R.string.ai_price_known, MyAiTexts.money(known.inputPerMillion),
                        MyAiTexts.money(known.outputPerMillion));
        MyAiTexts.addRow(modelRows, state.model == null ? getString(R.string.ai_model_none) : state.model, priceLine,
                getString(R.string.ai_model_choose), row -> chooseModel());
        MyAiTexts.hideLastDivider(modelRows);
    }

    private void renderStatus() {
        statusText.setText(MyAiTexts.status(this, state, testCall != null));
        boolean showDetail = state.statusDetail != null && state.status != AiState.Status.CONNECTED
                && state.status != AiState.Status.TEST_FAILED && testCall == null;
        statusDetail.setVisibility(showDetail ? View.VISIBLE : View.GONE);
        statusDetail.setText(showDetail ? getString(R.string.ai_status_detail, state.statusDetail) : null);
        testButton.setText(state.status == AiState.Status.QUOTA_PAUSED ? R.string.ai_check_again : R.string.ai_test);
        testButton.setEnabled(testCall == null);
    }

    private void setMode(AiState.Mode mode) {
        state.mode = mode;
        session.save();
        render();
    }

    private void chooseProvider() {
        AiProviderType[] providers = AiProviderType.userProviders();
        String[] labels = new String[providers.length];
        int checked = -1;
        for (int i = 0; i < providers.length; i++) {
            labels[i] = providers[i].label;
            if (providers[i] == state.provider) {
                checked = i;
            }
        }
        ChoiceSheet.show(this, this.getString(R.string.my_ai_provider_label), null, labels, null, checked, 0, which -> {
                    setProvider(providers[which]);
                });
    }

    private void setProvider(AiProviderType provider) {
        if (provider == state.provider) {
            return;
        }
        state.provider = provider;
        // Claude Opus 5.5 is Anthropic's current default model; the others are picked from the key's model list.
        state.model = provider == AiProviderType.ANTHROPIC ? "claude-opus-5-5" : null;
        state.priceInPerMillion = 0;
        state.priceOutPerMillion = 0;
        state.pausedUntilMillis = 0;
        state.setStatus(session.credentials().has(provider) ? AiState.Status.KEY_SAVED : AiState.Status.NOT_SET_UP,
                null, System.currentTimeMillis());
        session.save();
        render();
    }

    private static String text(EditText field) {
        return field.getText() == null ? "" : field.getText().toString();
    }

    private void saveKey() {
        if (state.provider == null) {
            chooseProvider();
            return;
        }
        String key = text(keyInput).replaceAll("\\s", "");
        if (key.isEmpty()) {
            keyLayout.setError(getString(R.string.ai_key_empty));
            return;
        }
        keyLayout.setError(null);
        storeKey(state.provider, key);
        keyInput.setText("");
    }

    private void storeKey(AiProviderType provider, String key) {
        try {
            session.credentials().save(provider, key);
        } catch (Exception keystore) {
            showMessage(getString(R.string.fail_generic, keystore.getClass().getSimpleName()));
            return;
        }
        // A saved key is not a connection: only a test that passes gives "Connected".
        state.setStatus(AiState.Status.KEY_SAVED, null, System.currentTimeMillis());
        state.pausedUntilMillis = 0;
        session.save();
        render();
    }

    private void confirmDeleteKey() {
        MyAiTexts.confirm(this, 0, getString(R.string.ai_key_delete_confirm, state.provider.label),
                R.string.ai_key_delete, () -> {
                    session.credentials().delete(state.provider);
                    state.setStatus(AiState.Status.NOT_SET_UP, null, System.currentTimeMillis());
                    session.save();
                    render();
                });
    }

    private void saveEndpoint() {
        String address = text(endpointInput);
        String problem = EndpointPolicy.validate(address);
        if (problem != null) {
            endpointLayout.setError(problem);
            return;
        }
        endpointLayout.setError(null);
        state.baseUrl = EndpointPolicy.normalize(address);
        state.setStatus(session.credentials().has(state.provider) ? AiState.Status.KEY_SAVED
                : AiState.Status.NOT_SET_UP, null, System.currentTimeMillis());
        session.save();
        render();
    }

    /** The current provider with its saved key, or null after telling the user what is missing. */
    private AiProvider providerOrExplain() {
        if (state.provider == null) {
            chooseProvider();
            return null;
        }
        String key = session.credentials().load(state.provider);
        if (key == null) {
            showMessage(R.string.ai_test_need_key);
            return null;
        }
        AiProvider provider = session.provider(state.provider, key, state.baseUrl);
        if (provider == null) {
            endpointLayout.setError(EndpointPolicy.validate(state.baseUrl));
        }
        return provider;
    }

    private void chooseModel() {
        AiProvider provider = providerOrExplain();
        if (provider == null) {
            return;
        }
        showMessage(R.string.ai_model_loading);
        // Listing models is a free request: it does not generate tokens.
        provider.listModels(new AiProvider.ModelsCallback() {
            @Override
            public void onModels(List<String> models) {
                if (!isFinishing()) {
                    showModelList(models);
                }
            }

            @Override
            public void onError(AiError error) {
                if (!isFinishing()) {
                    showMessage(getString(R.string.ai_model_list_failed, error.getMessage()));
                    typeModel();
                }
            }
        });
    }

    private void showModelList(List<String> models) {
        List<String> items = new ArrayList<>(models);
        items.add(getString(R.string.ai_model_manual));
        ChoiceSheet.show(this, getString(R.string.ai_model_choose), null, items.toArray(new String[0]),
                null, models.indexOf(state.model), 0, which -> {
                    if (which == models.size()) {
                        typeModel();
                    } else {
                        setModel(models.get(which));
                    }
                });
    }

    private void typeModel() {
        MyAiTexts.ask(this, getString(R.string.ai_model_manual), state.model, this::setModel);
    }

    private void setModel(String model) {
        String clean = model.trim();
        if (clean.isEmpty() || clean.equals(state.model)) {
            return;
        }
        state.model = clean;
        state.priceInPerMillion = 0;
        state.priceOutPerMillion = 0;
        // A new model needs its own test before it counts as connected.
        state.setStatus(AiState.Status.KEY_SAVED, null, System.currentTimeMillis());
        session.save();
        render();
    }

    private void confirmTest() {
        AiProvider provider = providerOrExplain();
        if (provider == null) {
            return;
        }
        if (state.model == null) {
            showMessage(R.string.ai_test_need_model);
            return;
        }
        MyAiTexts.confirm(this, R.string.ai_test_title, getString(R.string.ai_test_text, state.provider.label, state.model),
                R.string.ai_test_send, () -> runTest(provider));
    }

    private void runTest(AiProvider provider) {
        testCall = CoachRouter.testConnection(state, session::save, provider, System::currentTimeMillis,
                (status, error) -> {
                    testCall = null;
                    if (!isFinishing()) {
                        render();
                    }
                });
        renderStatus();
    }

    private void setFallback(boolean on) {
        if (!on) {
            state.fallbackEnabled = false;
            session.save();
            return;
        }
        // The user must read where their data goes before the fallback can be switched on.
        fallbackSwitch.setChecked(false);
        MyAiTexts.confirm(this, R.string.ai_fallback_consent_title, getString(R.string.ai_fallback_consent_text),
                R.string.ai_fallback_agree, () -> {
                    state.fallbackConsented = true;
                    state.fallbackEnabled = true;
                    session.save();
                    render();
                });
    }
}
