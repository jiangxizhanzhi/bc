package com.cyberpeace.cr.teamtrain.service.bo;

import lombok.Data;

@Data
public class XdDemoDataRunResult {
    private int generatedRooms;
    private boolean stopped;
    private String message;

    public void addRoom() {
        generatedRooms++;
    }
}
