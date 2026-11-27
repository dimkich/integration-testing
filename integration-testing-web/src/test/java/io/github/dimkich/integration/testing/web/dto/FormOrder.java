package io.github.dimkich.integration.testing.web.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FormOrder {
    private String amount;
    private FormAddress address;
    private List<String> tags;
    private String[] codes;
}
