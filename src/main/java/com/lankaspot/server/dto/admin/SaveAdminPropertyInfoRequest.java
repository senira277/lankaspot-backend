package com.lankaspot.server.dto.admin;

import com.lankaspot.server.dto.advertiser.savePropertyInfo.SavePropertyInfoRequest;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
public class SaveAdminPropertyInfoRequest extends SavePropertyInfoRequest {
    //it's savePropertyInfoRequest but with additional fields
    private String customerName;
    private String customerEmail;
    private List<String> customerPhoneNumber;
}
