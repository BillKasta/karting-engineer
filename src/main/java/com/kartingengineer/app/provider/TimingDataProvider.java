package com.kartingengineer.app.provider;

import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.model.Race;

import java.util.List;

public interface TimingDataProvider {

    Race getRace();

    List<Lap> getAllLaps();

    List<Lap> getTeamLaps(int teamId);

    String getProviderName();

}
