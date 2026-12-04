require "spec_helper"
require "pry"
require_relative "../../_shared"
require_relative "../_common"
require "faker"
require "marcel"

describe "Inventory option images" do
  include_context :setup_models_api_model, "inventory_manager"
  include_context :generate_session_header

  let(:pool_id) { @inventory_pool.id }
  let(:cookie_header) { @cookie_header }
  let(:client) { plain_faraday_json_client(cookie_header) }
  let(:option) { FactoryBot.create(:option, inventory_pool: @inventory_pool) }
  let(:option_path) { "/inventory/#{pool_id}/options/#{option.id}" }

  let(:path_png) { File.expand_path("spec/files/500-kb.png", Dir.pwd) }
  let(:path_jpg) { File.expand_path("spec/files/600-kb.jpg", Dir.pwd) }
  let(:path_pdf) { File.expand_path("spec/files/300-kb.pdf", Dir.pwd) }

  def upload_image(file_path)
    File.open(file_path, "rb") do |file|
      json_client_post(
        "#{option_path}/images/",
        body: file,
        headers: cookie_header.merge(
          "Content-Type" => Marcel::MimeType.for(file),
          "X-Filename" => File.basename(file.path),
          "Content-Length" => File.size(file.path).to_s
        ),
        is_binary: true
      )
    end
  end

  def patch_cover(image_id)
    json_client_patch(option_path,
      body: {is_cover: image_id},
      headers: cookie_header)
  end

  it "rejects unsupported file types" do
    resp = upload_image(path_pdf)
    expect(resp.status).to eq(400)
    expect(resp.body["message"]).to eq("Unsupported file type")
  end

  context "with uploaded image" do
    before :each do
      @upload = upload_image(path_png)
      expect(@upload.status).to eq(200)
      @image_id = @upload.body["image"]["id"]
    end

    it "stores image and thumbnail for option" do
      expect(@upload.body["option_id"]).to eq(option.id)
      images = Image.where(target_id: option.id).all
      expect(images.map(&:target_type).uniq).to eq(["Option"])
      expect(images.map(&:thumbnail)).to contain_exactly(false, true)
    end

    it "lists images of option" do
      resp = client.get "#{option_path}/images/"
      expect(resp.status).to eq(200)
      expect(resp.body.map { |i| i["target_id"] }.uniq).to eq([option.id])
    end

    it "fetches image and thumbnail as png" do
      ["", "/thumbnail"].each do |suffix|
        resp = client.get "#{option_path}/images/#{@image_id}#{suffix}" do |req|
          req.headers["Accept"] = "image/png"
        end
        expect(resp.status).to eq(200)
        expect(resp.headers["content-type"]).to eq("image/png")
      end
    end

    it "returns images in option without cover" do
      resp = client.get option_path
      expect(resp.status).to eq(200)
      expect(resp.body["images"].count).to eq(1)
      expect(resp.body["images"][0]["is_cover"]).to eq(false)
      expect(resp.body["images"][0]["url"]).to eq("#{option_path}/images/#{@image_id}")
    end

    it "sets cover image" do
      upload_image(path_jpg)

      resp = patch_cover(@image_id)
      expect(resp.status).to eq(200)
      expect(resp.body["cover_image_id"]).to eq(@image_id)

      resp = client.get option_path
      covers = resp.body["images"].select { |i| i["is_cover"] }
      expect(covers.map { |i| i["id"] }).to eq([@image_id])
    end

    it "refuses cover image of other target" do
      other = FactoryBot.create(:image, :for_option)
      resp = patch_cover(other.id)
      expect(resp.status).to eq(404)
      expect(option.reload.cover_image_id).to be_nil
    end

    it "deletes image and unsets cover" do
      patch_cover(@image_id)

      resp = json_client_delete("#{option_path}/images/#{@image_id}",
        headers: cookie_header)
      expect(resp.status).to eq(200)
      expect(Image.where(target_id: option.id).count).to eq(0)
      expect(option.reload.cover_image_id).to be_nil
    end

    it "deletes images when deleting option" do
      resp = json_client_delete(option_path, headers: cookie_header)
      expect(resp.status).to eq(200)
      expect(Image.where(target_id: option.id).count).to eq(0)
    end

    it "returns option image url in inventory list" do
      patch_cover(@image_id)

      resp = client.get "/inventory/#{pool_id}/list/?type=option"
      expect(resp.status).to eq(200)
      row = resp.body.find { |r| r["id"] == option.id }
      expect(row["image"]["url"]).to eq("#{option_path}/images/#{@image_id}")
    end
  end
end
