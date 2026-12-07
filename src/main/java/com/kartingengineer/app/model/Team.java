package com.kartingengineer.app.model;

public class Team {

    private final int id;

    private final String name;

    private int kartNumber;

    private TeamStatus status;

    public Team(
            int id,
            String name,
            int kartNumber) {

        this.id = id;

        this.name = name;

        this.kartNumber = kartNumber;

        this.status = TeamStatus.ON_TRACK;
    }

    public int getId() {

        return id;
    }

    public String getName() {

        return name;
    }

    public int getKartNumber() {

        return kartNumber;
    }

    public void setKartNumber(int kartNumber) {

        this.kartNumber = kartNumber;
    }

    public TeamStatus getStatus() {

        return status;
    }

    public void setStatus(TeamStatus status) {

        this.status = status;
    }
}
