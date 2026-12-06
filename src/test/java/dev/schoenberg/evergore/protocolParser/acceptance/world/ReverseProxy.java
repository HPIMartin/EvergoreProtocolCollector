package dev.schoenberg.evergore.protocolParser.acceptance.world;

public class ReverseProxy {
	private String address;

	public void named(String networkAddress) {
		address = networkAddress;
	}

	public String address() {
		if (address == null) {
			throw new AssertionError("the operator has named no reverse proxy in this scenario");
		}
		return address;
	}
}
