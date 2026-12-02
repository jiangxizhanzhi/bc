package com.cyberpeace.cr.teamtrain.service.bo;

import com.cyberpeace.common.model.user.UserInfo;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class XdDemoDataOptions {
    private List<UserOption> students;
    private List<UserOption> teachers;
    private boolean generationEnabled;
    private String timeZone;

    @Data
    public static class UserOption {
        private final String id;
        private final String username;
        private final String name;
        private final String organizationId;

        public UserOption(UserInfo user) {
            id = user.getUserId();
            username = user.getUserName();
            name = user.getName();
            organizationId = user.getOrganizationId();
        }
    }
}
