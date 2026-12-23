require "spec_helper"
require "nokogiri"

describe "Instance banner" do
  let(:http_client) { plain_faraday_html_client }

  def set_banner(text)
    database[:system_and_security_settings].update(instance_banner_text: text)
  end

  it "is absent when the text is not set" do
    resp = http_client.get "/inventory/"
    expect(resp.status).to eq 200
    expect(resp.headers["x-robots-tag"]).to be_nil
    doc = Nokogiri::HTML(resp.body)
    expect(doc.at_css("#leihs-instance-banner")).to be_nil
    expect(doc.at_css("meta[name='robots']")).to be_nil
  end

  it "is on the sign-in page and SPA pages when set" do
    set_banner "STAGING"
    ["/sign-in", "/inventory/", "/inventory/some/client/route"].each do |path|
      resp = http_client.get path
      expect(resp.status).to eq 200
      expect(resp.headers["x-robots-tag"]).to eq "noindex, nofollow"
      doc = Nokogiri::HTML(resp.body)
      expect(doc.css("body > #leihs-instance-banner").map(&:text)).to eq ["STAGING"]
      expect(doc.at_css("head > meta[name='robots']")["content"])
        .to eq "noindex,nofollow"
    end
  end
end
