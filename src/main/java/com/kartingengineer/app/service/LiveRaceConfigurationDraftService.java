package com.kartingengineer.app.service;

import com.kartingengineer.app.model.LiveRaceConfiguration;

import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class LiveRaceConfigurationDraftService {

    private final LiveRaceConfigurationValidator validator;

    private LiveRaceConfiguration draft;

    public LiveRaceConfigurationDraftService(
            LiveRaceConfigurationValidator validator) {

        this.validator = validator;
    }

    public synchronized LiveRaceConfiguration saveDraft(
            LiveRaceConfiguration configuration) {

        validator.validateConfiguration(configuration);

        draft = configuration;

        return draft;
    }

    public synchronized Optional<LiveRaceConfiguration> getDraft() {

        return Optional.ofNullable(draft);
    }

    public synchronized boolean hasDraft() {

        return draft != null;
    }

    public synchronized void clearDraft() {

        draft = null;
    }
}