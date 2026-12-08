import { z } from "zod"

export const schema = z.object({
  product: z.string().min(1),
  inventory_code: z.string().min(1),
  version: z.string().optional(),
  price: z.coerce.number().lt(1000000).gte(0).multipleOf(0.01),
  images: z
    .array(
      z.object({
        id: z.string().nullable(),
        file: z.instanceof(File).optional(),
        is_cover: z.boolean(),
      }),
    )
    .optional(),
})

export const structure = [
  {
    title: "pool.option.option.title",
    blocks: [
      {
        name: "product",
        label: "pool.option.option.blocks.product.label",
        component: "input",
        props: {
          "auto-complete": "off",
        },
      },
      {
        name: "version",
        label: "pool.option.option.blocks.version.label",
        component: "input",
        props: {
          type: "text",
          "auto-complete": "off",
        },
      },
      {
        name: "inventory_code",
        label: "pool.option.option.blocks.inventory_code.label",
        component: "input",
        props: {
          type: "text",
          "auto-complete": "off",
        },
      },
      {
        name: "price",
        label: "pool.option.option.blocks.price.label",
        component: "price",
        props: {
          "auto-complete": "off",
        },
      },
    ],
  },
  {
    title: "pool.option.images.title",
    blocks: [
      {
        name: "images",
        label: "pool.option.images.blocks.images.label",
        component: "image-dropzone",
        props: {
          sortable: false,
          multiple: true,
          filetypes: "jpeg,png",
        },
      },
    ],
  },
]
