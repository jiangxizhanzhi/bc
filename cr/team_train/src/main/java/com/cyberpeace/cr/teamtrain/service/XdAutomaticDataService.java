package com.cyberpeace.cr.teamtrain.service;

import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataRunResult;

public interface XdAutomaticDataService {

    void automatic();

    XdDemoDataRunResult runConfig(String id);

}
