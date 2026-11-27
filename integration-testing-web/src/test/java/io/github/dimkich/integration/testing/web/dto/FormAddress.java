package io.github.dimkich.integration.testing.web.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FormAddress {
    private String city;
    private String zip;
}
